#!/usr/bin/env python3
"""Check accepted-practice diaries, evaluations and password changes on local demo data."""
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
PREFIX = 'tr' + uuid.uuid4().hex[:14]
PASSWORD = 'TrackingTest123!'
NEW_PASSWORD = 'TrackingReplacement456!'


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
            response = self.opener.open(urllib.request.Request(BASE + path, data=data, headers=headers, method=method), timeout=30)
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
        return self.mutate('/api/auth/login', 'POST', {'username': username, 'password': password, 'role': role})[0]


def sql(statement):
    return subprocess.run(['docker', 'compose', 'exec', '-T', 'database', 'psql', '-U', 'internhub', '-d', 'internhub', '-v', 'ON_ERROR_STOP=1', '-At'],
                          input=statement, text=True, capture_output=True, check=True, cwd=ROOT).stdout.strip()


def cleanup():
    accounts = f"SELECT id FROM user_accounts WHERE LEFT(username,{len(PREFIX)})='{PREFIX}'"
    students = 'SELECT id FROM students WHERE account_id IN (' + accounts + ')'
    applications = 'SELECT id FROM applications WHERE student_id IN (' + students + ')'
    companies = 'SELECT id FROM companies WHERE account_id IN (' + accounts + ')'
    sql('BEGIN; DELETE FROM weekly_entries WHERE application_id IN (' + applications + '); DELETE FROM company_evaluations WHERE application_id IN (' + applications + '); '
        'DELETE FROM faculty_evaluations WHERE application_id IN (' + applications + '); DELETE FROM applications WHERE id IN (' + applications + '); '
        'DELETE FROM cv_profiles WHERE student_id IN (' + students + '); DELETE FROM students WHERE account_id IN (' + accounts + '); '
        'DELETE FROM internships WHERE company_id IN (' + companies + '); DELETE FROM companies WHERE account_id IN (' + accounts + '); '
        'DELETE FROM user_accounts WHERE id IN (' + accounts + '); '
        f"DELETE FROM technologies WHERE LEFT(name,{len(PREFIX)})='{PREFIX}' AND NOT EXISTS(SELECT 1 FROM internship_technologies WHERE technology_id=technologies.id); COMMIT;")


def main():
    faculty, student, other_student, company, foreign = (Client() for _ in range(5))
    assert faculty.login('faculty.demo', 'FACULTY', 'InternHub123!') == 200
    for suffix, client in [('s', student), ('t', other_student)]:
        assert faculty.mutate('/api/faculty/students', 'POST', {'username': PREFIX + suffix, 'password': PASSWORD, 'indexNumber': PREFIX + suffix,
            'firstName': 'Diary', 'lastName': suffix, 'email': PREFIX + suffix + '@example.test'})[0] == 201
        assert client.login(PREFIX + suffix, 'STUDENT') == 200
    companies = []
    for suffix, client in [('c', company), ('d', foreign)]:
        code, item = faculty.mutate('/api/faculty/companies', 'POST', {'username': PREFIX + suffix, 'password': PASSWORD, 'name': PREFIX + suffix,
            'email': PREFIX + suffix + '@example.test', 'active': True})
        assert code == 201
        companies.append(item)
        assert client.login(PREFIX + suffix, 'COMPANY') == 200
    monday = dt.date.today() + dt.timedelta(days=7 - dt.date.today().weekday())
    internships, applications = [], []
    for index, status in enumerate(('ACCEPTED', 'PENDING', 'REJECTED')):
        code, internship = company.mutate('/api/company/internships', 'POST', {'title': PREFIX + f' Practice {index}', 'description': 'Practice tracking',
            'requirements': '', 'startDate': (monday + dt.timedelta(days=2)).isoformat(), 'endDate': (monday + dt.timedelta(days=20)).isoformat(),
            'status': 'PUBLISHED', 'technologies': [PREFIX + ' Java']})
        assert code == 201, (code, internship)
        internships.append(internship)
        code, application = student.mutate('/api/student/internships/' + str(internship['id']) + '/applications', 'POST', {})
        assert code == 201
        applications.append(application)
        if status != 'PENDING':
            assert company.mutate('/api/company/applications/' + str(application['id']) + '/decision', 'POST', {'status': status})[0] == 200
    application_id = applications[0]['id']
    roots = {role: '/api/' + role + '/practices/' + str(application_id) for role in ('student', 'company', 'faculty')}
    student_root, company_root, faculty_root = (roots[x] for x in ('student', 'company', 'faculty'))
    assert student.request('/api/student/practices?q=' + PREFIX)[1]['totalElements'] == 1
    assert application_id in {item['applicationId'] for item in company.request('/api/company/practices')[1]['items']}
    detail = student.request(student_root)[1]
    assert detail['companyEvaluation']['revision'] == detail['facultyEvaluation']['revision'] == 0
    assert detail['gradeMin'] == 1 and detail['gradeMax'] == 10
    assert 'no-store' in student.headers.get('Cache-Control', '')
    for application in applications[1:]:
        for client, role in ((student, 'student'), (company, 'company'), (faculty, 'faculty')):
            assert client.request('/api/' + role + '/practices/' + str(application['id']))[0] == 404
    assert other_student.request(student_root)[0] == foreign.request(company_root)[0] == 404
    assert Client().request(student_root)[0] == 401
    assert company.request(student_root)[0] == faculty.request(student_root)[0] == 403
    entry_path = student_root + '/entries/' + monday.isoformat()
    text = 'ČĆŽŠĐ — Софтвер. 100%_' + chr(92) + ' <script>literal</script>'
    assert student.request(entry_path, 'PUT', {'activities': text, 'revision': 0})[0] == 403
    for date in (monday + dt.timedelta(days=1), monday - dt.timedelta(days=7), monday + dt.timedelta(days=28)):
        assert student.mutate(student_root + '/entries/' + date.isoformat(), 'PUT', {'activities': text, 'revision': 0})[0] == 400
    for activities in ('', ' ', 'x' * 5001):
        assert student.mutate(entry_path, 'PUT', {'activities': activities, 'revision': 0})[0] == 400
    assert student.mutate(entry_path, 'PUT', {'activities': text, 'revision': 0.9})[0] == 400
    code, entry = student.mutate(entry_path, 'PUT', {'activities': text, 'revision': 0})
    assert code == 200 and entry['revision'] > 0 and entry['activities'] == text
    assert student.mutate(entry_path, 'PUT', {'activities': 'duplicate', 'revision': 0})[0] == 409
    assert other_student.mutate(entry_path, 'PUT', {'activities': 'foreign', 'revision': entry['revision']})[0] == 404
    for client, role in ((student, 'student'), (company, 'company'), (faculty, 'faculty')):
        entries = client.request(roots[role] + '/entries')[1]
        assert entries['items'][0]['activities'] == text
    query = urllib.parse.quote('%_' + chr(92))
    assert student.request(student_root + '/entries?q=' + query)[1]['totalElements'] == 1
    second_week = (monday + dt.timedelta(days=7)).isoformat()
    third_week = (monday + dt.timedelta(days=14)).isoformat()
    assert student.mutate(student_root + '/entries/' + second_week, 'PUT', {'activities': 'Second week', 'revision': 0})[0] == 200
    assert student.mutate(student_root + '/entries/' + third_week, 'PUT', {'activities': 'Third week', 'revision': 0})[0] == 200
    assert student.request(student_root + '/entries?size=1')[1]['totalPages'] == 3
    parallel = [Client(), Client()]
    for client in parallel:
        assert client.login(PREFIX + 's', 'STUDENT') == 200
    tokens = [client.token() for client in parallel]
    with concurrent.futures.ThreadPoolExecutor(max_workers=2) as pool:
        results = list(pool.map(lambda pair: pair[0].request(entry_path, 'PUT', {'activities': 'Concurrent update', 'revision': entry['revision']}, pair[1]), zip(parallel, tokens)))
    assert sorted(code for code, _ in results) == [200, 409]
    latest = next(body for code, body in results if code == 200)
    assert student.mutate(entry_path + '?revision=' + str(entry['revision']), 'DELETE')[0] == 409
    assert student.mutate(entry_path + '?revision=' + str(latest['revision']), 'DELETE')[0] == 204
    code, recreated = student.mutate(entry_path, 'PUT', {'activities': text, 'revision': 0})
    assert code == 200 and recreated['revision'] > latest['revision']
    assert student.mutate(entry_path, 'PUT', {'activities': 'Old deleted draft', 'revision': entry['revision']})[0] == 409
    evaluation = {'feedback': 'Company feedback ČĆŽŠĐ <script>literal</script>', 'grade': 8, 'revision': 0}
    assert company.mutate(company_root + '/evaluation', 'PUT', {**evaluation, 'grade': 8.9})[0] == 400
    assert company.mutate(company_root + '/evaluation', 'PUT', evaluation)[0] == 200
    assert company.mutate(company_root + '/evaluation', 'PUT', evaluation)[0] == 409
    assert foreign.mutate(company_root + '/evaluation', 'PUT', evaluation)[0] == 404
    assert student.mutate(company_root + '/evaluation', 'PUT', evaluation)[0] == 403
    assert company.mutate(company_root + '/evaluation', 'PUT', {'feedback': '', 'grade': 8, 'revision': 1})[0] == 400
    assert faculty.mutate(faculty_root + '/evaluation', 'PUT', {'feedback': 'Faculty assessment', 'grade': None, 'revision': 0})[0] == 400
    assert faculty.mutate(faculty_root + '/evaluation', 'PUT', {'feedback': 'Faculty assessment', 'grade': 11, 'revision': 0})[0] == 400
    assert faculty.mutate(faculty_root + '/evaluation', 'PUT', {'feedback': 'Faculty assessment', 'grade': 9, 'revision': 0})[0] == 200
    visible = student.request(student_root)[1]
    assert visible['companyEvaluation']['grade'] == 8 and visible['facultyEvaluation']['grade'] == 9
    assert faculty.mutate(faculty_root + '/evaluation', 'PUT', {'feedback': 'stale', 'grade': 10, 'revision': 0})[0] == 409
    assert company.mutate('/api/company/internships/' + str(internships[0]['id']), 'PUT', {**internships[0], 'status': 'CLOSED'})[0] == 200
    assert student.request(student_root + '/entries')[1]['totalElements'] == 3

    # Use independent sessions to prove persisted credential-version revocation.
    other_session = Client()
    assert other_session.login(PREFIX + 'c', 'COMPANY') == 200
    password_path = '/api/company/password'
    assert company.request(password_path, 'POST', {'currentPassword': PASSWORD, 'newPassword': NEW_PASSWORD})[0] == 403
    assert company.mutate(password_path, 'POST', {'currentPassword': 'incorrect', 'newPassword': NEW_PASSWORD})[0] == 400
    assert company.request('/api/auth/me')[0] == 200
    assert company.mutate(password_path, 'POST', {'currentPassword': PASSWORD, 'newPassword': 'č' * 37})[0] == 400
    assert company.mutate(password_path, 'POST', {'currentPassword': PASSWORD, 'newPassword': NEW_PASSWORD})[0] == 204
    assert company.request('/api/auth/me')[0] == other_session.request('/api/auth/me')[0] == 401
    assert Client().login(PREFIX + 'c', 'COMPANY') == 401
    company = Client()
    assert company.login(PREFIX + 'c', 'COMPANY', NEW_PASSWORD) == 200
    assert set(company.request('/api/auth/me')[1]) == {'id', 'username', 'role'}
    assert faculty.mutate('/api/faculty/companies/' + str(companies[0]['id']) + '/status', 'PATCH', {'active': False})[0] == 200
    assert student.request(student_root)[1]['facultyEvaluation']['grade'] == 9
    assert faculty.request(faculty_root + '/entries')[1]['totalElements'] == 3
    assert company.request(company_root)[0] == 401
    print('PASS: accepted-only ownership, weekly validation/search/pagination, concurrent revision checks and delete/recreate protection, independent evaluations, closed/inactive retention, and password/session revocation.')


if __name__ == '__main__':
    try:
        main()
    finally:
        cleanup()
