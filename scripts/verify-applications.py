#!/usr/bin/env python3
"""Verify student catalog, application history and company decisions on local demo data."""
import concurrent.futures
import datetime as dt
import http.cookiejar
import json
from pathlib import Path
import subprocess
import urllib.error
import urllib.parse
import urllib.request
import uuid

ROOT = Path(__file__).resolve().parent.parent
BASE = 'http://localhost:8080'
PREFIX = 'ap' + uuid.uuid4().hex[:14]
PASSWORD = 'ApplicationTest123!'


class Client:
    def __init__(self):
        self.opener = urllib.request.build_opener(urllib.request.HTTPCookieProcessor(http.cookiejar.CookieJar()))
        self.headers = {}

    def request(self, path, method='GET', data=None, headers=None):
        headers = dict(headers or {})
        if isinstance(data, dict):
            data = json.dumps(data).encode()
            headers['Content-Type'] = 'application/json'
        try:
            response = self.opener.open(urllib.request.Request(BASE + path, data=data, headers=headers, method=method), timeout=20)
        except urllib.error.HTTPError as error:
            response = error
        self.headers = response.headers
        body = response.read()
        return response.status, json.loads(body) if body else None

    def token(self):
        code, body = self.request('/api/auth/csrf')
        assert code == 200
        return {body['headerName']: body['token']}

    def mutate(self, path, method, data=None):
        return self.request(path, method, data, self.token())

    def login(self, username, role, password=PASSWORD):
        assert self.mutate('/api/auth/login', 'POST', {'username': username, 'password': password, 'role': role})[0] == 200


def sql(statement):
    return subprocess.run(['docker', 'compose', 'exec', '-T', 'database', 'psql', '-U', 'internhub', '-d', 'internhub', '-v', 'ON_ERROR_STOP=1', '-At'],
                          input=statement, text=True, capture_output=True, check=True, cwd=ROOT).stdout.strip()


def cleanup():
    accounts = f"SELECT id FROM user_accounts WHERE LEFT(username,{len(PREFIX)})='{PREFIX}'"
    students = 'SELECT id FROM students WHERE account_id IN (' + accounts + ')'
    companies = 'SELECT id FROM companies WHERE account_id IN (' + accounts + ')'
    sql('BEGIN; DELETE FROM applications WHERE student_id IN (' + students + '); '
        'DELETE FROM cv_profiles WHERE student_id IN (' + students + '); DELETE FROM students WHERE account_id IN (' + accounts + '); '
        'DELETE FROM internships WHERE company_id IN (' + companies + '); DELETE FROM companies WHERE account_id IN (' + accounts + '); '
        'DELETE FROM user_accounts WHERE id IN (' + accounts + '); '
        f"DELETE FROM technologies WHERE LEFT(name,{len(PREFIX)})='{PREFIX}' AND NOT EXISTS(SELECT 1 FROM internship_technologies WHERE technology_id=technologies.id); COMMIT;")


def main():
    faculty, student, other_student, company, foreign = (Client() for _ in range(5))
    faculty.login('faculty.demo', 'FACULTY', 'InternHub123!')
    for suffix, client in [('s', student), ('t', other_student)]:
        code, _ = faculty.mutate('/api/faculty/students', 'POST', {
            'username': PREFIX + suffix, 'password': PASSWORD, 'indexNumber': PREFIX + suffix,
            'firstName': 'Application', 'lastName': suffix, 'email': PREFIX + suffix + '@example.test'})
        assert code == 201
        client.login(PREFIX + suffix, 'STUDENT')
    companies = []
    for suffix, client in [('c', company), ('d', foreign)]:
        code, item = faculty.mutate('/api/faculty/companies', 'POST', {
            'username': PREFIX + suffix, 'password': PASSWORD, 'name': PREFIX + suffix,
            'email': PREFIX + suffix + '@example.test', 'active': True})
        assert code == 201
        companies.append(item)
        client.login(PREFIX + suffix, 'COMPANY')
    today = dt.date.today()

    def create(title, status='PUBLISHED', past=False, client=company, technologies=None):
        data = {'title': title, 'description': 'Literal <script>example</script> & details', 'requirements': 'Basic knowledge',
                'startDate': (today + dt.timedelta(days=-20 if past else 1)).isoformat(),
                'endDate': (today + dt.timedelta(days=-1 if past else 20)).isoformat(), 'status': status,
                'technologies': technologies if technologies is not None else [PREFIX + ' Java']}
        code, result = client.mutate('/api/company/internships', 'POST', data)
        assert code == 201
        return result

    def catalog(**params):
        code, page = student.request('/api/student/internships?' + urllib.parse.urlencode(params))
        assert code == 200
        return page

    target = create(PREFIX + r' 100%_\ ČĆŽŠĐ')
    second = create(PREFIX + ' Second', technologies=[PREFIX + ' Angular'])
    third = create(PREFIX + ' Foreign', client=foreign)
    hidden = [create(PREFIX + status, status) for status in ('DRAFT', 'CLOSED', 'ARCHIVED')]
    hidden.append(create(PREFIX + ' Ended', past=True))
    filters = student.request('/api/student/internships/filters')[1]
    tech = next(x['id'] for x in filters['technologies'] if x['name'] == PREFIX + ' Java')
    assert companies[0]['id'] in {x['id'] for x in filters['companies']}
    assert {x['id'] for x in catalog(q=PREFIX)['items']} == {target['id'], second['id'], third['id']}
    assert {x['id'] for x in catalog(q=PREFIX, companyId=companies[0]['id'])['items']} == {target['id'], second['id']}
    assert [x['id'] for x in catalog(q=PREFIX, companyId=companies[0]['id'], technologyId=tech)['items']] == [target['id']]
    assert [x['id'] for x in catalog(q='%_' + chr(92))['items']] == [target['id']], 'Search treated literal characters as wildcards'
    assert catalog(q=PREFIX.upper())['totalElements'] == 3
    assert catalog(q="' OR 1=1 --")['totalElements'] == 0
    first_page = catalog(q=PREFIX, size=1, page=0)
    next_page = catalog(q=PREFIX, size=1, page=1)
    assert first_page['totalPages'] == 3 and first_page['items'][0]['id'] != next_page['items'][0]['id']
    assert catalog(q=PREFIX, page=500)['items'] == []
    for query in ['page=-1', 'size=0', 'size=51', 'q=' + 'x' * 101, 'companyId=0', 'technologyId=-1', 'companyId=bad']:
        assert student.request('/api/student/internships?' + query)[0] == 400, query
    path = '/api/student/internships/' + str(target['id'])
    code, detail = student.request(path)
    assert code == 200 and detail['available'] and detail['applicationId'] is None
    assert 'no-store' in student.headers.get('Cache-Control', '')
    for item in hidden:
        hidden_path = '/api/student/internships/' + str(item['id'])
        assert student.request(hidden_path)[0] == student.mutate(hidden_path + '/applications', 'POST', {})[0] == 404
    assert student.request(path + '/applications', 'POST', {})[0] == 403
    assert Client().request('/api/student/internships')[0] == 401
    for client in (company, faculty):
        assert client.request('/api/student/internships')[0] == 403
        assert client.mutate(path + '/applications', 'POST', {})[0] == 403

    # Independent sessions exercise concurrent duplicate submission against the actual database.
    parallel = [Client(), Client()]
    for client in parallel:
        client.login(PREFIX + 's', 'STUDENT')
    tokens = [client.token() for client in parallel]
    with concurrent.futures.ThreadPoolExecutor(max_workers=2) as pool:
        results = list(pool.map(lambda pair: pair[0].request(path + '/applications', 'POST', {'studentId': -1}, pair[1]), zip(parallel, tokens)))
    assert sorted(code for code, _ in results) == [201, 409], results
    application = next(body for code, body in results if code == 201)
    application_path = '/api/student/applications/' + str(application['id'])
    assert student.request(path)[1]['applicationId'] == application['id']
    assert other_student.request(application_path)[0] == 404
    assert student.request(application_path)[1]['status'] == 'PENDING'
    assert student.request('/api/student/cv')[1]['revision'] == 0, 'Application must not require a saved CV'
    decision_path = '/api/company/applications/' + str(application['id']) + '/decision'
    assert foreign.mutate(decision_path, 'POST', {'status': 'ACCEPTED'})[0] == 404
    assert student.mutate(decision_path, 'POST', {'status': 'ACCEPTED'})[0] == 403
    assert company.request(decision_path, 'POST', {'status': 'ACCEPTED'})[0] == 403
    assert company.mutate(decision_path, 'POST', {'status': 'PENDING'})[0] == 400
    assert company.mutate(decision_path, 'POST', {'status': 'invalid'})[0] == 400
    assert student.request(application_path)[1]['status'] == 'PENDING'
    decision_clients = [Client(), Client()]
    for client in decision_clients:
        client.login(PREFIX + 'c', 'COMPANY')
    tokens = [client.token() for client in decision_clients]
    with concurrent.futures.ThreadPoolExecutor(max_workers=2) as pool:
        decisions = list(pool.map(lambda args: args[0].request(decision_path, 'POST', {'status': args[1]}, args[2]),
                                  zip(decision_clients, ['ACCEPTED', 'REJECTED'], tokens)))
    assert sorted(code for code, _ in decisions) == [200, 409], decisions
    final = student.request(application_path)[1]
    assert final['status'] in ('ACCEPTED', 'REJECTED') and final['decidedAt']
    assert company.mutate(decision_path, 'POST', {'status': final['status']})[0] == 409
    applications = [application]
    for item in (second, third):
        code, result = student.mutate('/api/student/internships/' + str(item['id']) + '/applications', 'POST', {})
        assert code == 201
        applications.append(result)
    desired = 'REJECTED' if final['status'] == 'ACCEPTED' else 'ACCEPTED'
    assert company.mutate('/api/company/applications/' + str(applications[1]['id']) + '/decision', 'POST', {'status': desired})[0] == 200
    history = student.request('/api/student/applications?q=' + PREFIX + '&size=50')[1]
    assert {x['status'] for x in history['items']} == {'PENDING', 'ACCEPTED', 'REJECTED'}
    assert history['totalElements'] == 3
    assert student.request('/api/student/applications?q=' + urllib.parse.quote('%_' + chr(92)))[1]['totalElements'] == 1
    assert other_student.request('/api/student/applications')[1]['totalElements'] == 0
    assert student.request('/api/student/applications?size=1')[1]['totalPages'] == 3
    assert company.mutate('/api/company/internships/' + str(target['id']), 'DELETE')[0] == 409
    closed = {**target, 'status': 'CLOSED'}
    assert company.mutate('/api/company/internships/' + str(target['id']), 'PUT', closed)[0] == 200
    assert student.request(path)[0] == 404
    assert not student.request(application_path)[1]['internship']['available']
    assert student.request(application_path)[1]['internship']['description'] == target['description']
    assert faculty.mutate('/api/faculty/companies/' + str(companies[0]['id']) + '/status', 'PATCH', {'active': False})[0] == 200
    assert student.request('/api/student/applications?q=' + PREFIX)[1]['totalElements'] == 3
    assert companies[0]['id'] not in {x['id'] for x in student.request('/api/student/internships/filters')[1]['companies']}
    assert student.mutate('/api/student/internships/' + str(second['id']) + '/applications', 'POST', {})[0] == 404
    print('PASS: catalog eligibility, literal search, filters and pagination; concurrent duplicate/decision protection, roles/CSRF/ownership, all-status private history and closed/inactive company retention.')


if __name__ == '__main__':
    try:
        main()
    finally:
        cleanup()
