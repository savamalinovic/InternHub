#!/usr/bin/env python3
"""Exercise faculty management against the running local development services."""
import csv
import http.cookiejar
import io
import json
import subprocess
import urllib.error
import urllib.request
import uuid
from pathlib import Path

ROOT = Path(__file__).resolve().parent.parent
BASE = 'http://localhost:8080'
PREFIX = 'fm' + uuid.uuid4().hex[:16]
PASSWORD = 'TestStudent123!'
HEADER = ['username', 'password', 'indexNumber', 'firstName', 'lastName', 'email']


class Client:
    def __init__(self):
        self.opener = urllib.request.build_opener(urllib.request.HTTPCookieProcessor(http.cookiejar.CookieJar()))

    def request(self, path, method='GET', data=None, headers=None):
        headers = dict(headers or {})
        if isinstance(data, dict):
            data = json.dumps(data).encode('utf-8')
            headers['Content-Type'] = 'application/json'
        req = urllib.request.Request(BASE + path, data=data, headers=headers, method=method)
        try:
            response = self.opener.open(req, timeout=15)
        except urllib.error.HTTPError as error:
            response = error
        raw = response.read()
        try:
            body = json.loads(raw) if raw else None
        except (json.JSONDecodeError, UnicodeDecodeError):
            body = None
        return response.status, body

    def token(self):
        code, body = self.request('/api/auth/csrf')
        assert code == 200, 'Could not obtain CSRF token'
        return {body['headerName']: body['token']}

    def login(self, username, role, password=PASSWORD):
        return self.request('/api/auth/login', 'POST',
                            {'username': username, 'password': password, 'role': role}, self.token())[0]

    def mutate(self, path, method, data):
        return self.request(path, method, data, self.token())


def sql(query):
    result = subprocess.run(['docker', 'compose', 'exec', '-T', 'database', 'psql', '-U', 'internhub',
                             '-d', 'internhub', '-v', 'ON_ERROR_STOP=1', '-At', '-c', query],
                            cwd=ROOT, check=True, capture_output=True, text=True)
    return result.stdout.strip()


def count_accounts(*suffixes):
    names = ','.join("'" + PREFIX + suffix + "'" for suffix in suffixes)
    return int(sql('SELECT count(*) FROM user_accounts WHERE username IN (' + names + ')'))


def cleanup():
    # The prefix is generated from hexadecimal UUID characters, never from external input.
    predicate = "left(username, " + str(len(PREFIX)) + ") = '" + PREFIX + "'"
    sql('BEGIN; '
        'DELETE FROM cv_profiles WHERE student_id IN (SELECT s.id FROM students s JOIN user_accounts a ON a.id=s.account_id WHERE ' + predicate + '); '
        'DELETE FROM students WHERE account_id IN (SELECT id FROM user_accounts WHERE ' + predicate + '); '
        'DELETE FROM companies WHERE account_id IN (SELECT id FROM user_accounts WHERE ' + predicate + '); '
        'DELETE FROM user_accounts WHERE ' + predicate + '; COMMIT;')


def student(suffix, index=None):
    return {'username': PREFIX + suffix, 'password': PASSWORD, 'indexNumber': index or PREFIX + suffix,
            'firstName': 'Alex', 'lastName': 'Example', 'email': PREFIX + suffix + '@example.test'}


def import_csv(client, rows, bom=False):
    output = io.StringIO(newline='')
    writer = csv.writer(output, lineterminator='\r\n')
    writer.writerow(HEADER)
    for row in rows:
        writer.writerow([row[field] for field in HEADER])
    content = output.getvalue().encode('utf-8-sig' if bom else 'utf-8')
    boundary = 'FacultyCheck' + uuid.uuid4().hex
    payload = (('--' + boundary + '\r\nContent-Disposition: form-data; name="file"; filename="students.csv"\r\n'
                'Content-Type: text/csv\r\n\r\n').encode() + content + ('\r\n--' + boundary + '--\r\n').encode())
    headers = {**client.token(), 'Content-Type': 'multipart/form-data; boundary=' + boundary}
    return client.request('/api/faculty/students/import', 'POST', payload, headers)


def expect_import_error(result, row=None):
    code, body = result
    assert code == 400 and body['imported'] == 0 and body['errors'], 'Expected import validation errors'
    assert all('row' in error and error.get('message') for error in body['errors']), 'Invalid error format'
    if row is not None:
        assert any(error['row'] == row for error in body['errors']), 'Error did not identify the expected row'


def main():
    faculty = Client()
    assert faculty.login('faculty.demo', 'FACULTY', 'InternHub123!') == 200, 'Faculty login failed'
    for role, username in [('STUDENT', 'student.demo'), ('COMPANY', 'company.demo')]:
        other = Client()
        assert other.login(username, role, 'InternHub123!') == 200, role + ' login failed'
        for resource in ('students', 'companies'):
            assert other.request('/api/faculty/' + resource)[0] == 403, role + ' accessed faculty list'

    for resource in ('students', 'companies'):
        path = '/api/faculty/' + resource
        code, page = faculty.request(path + '?page=0&size=10')
        assert code == 200 and all(k in page for k in ('items', 'page', 'size', 'totalElements', 'totalPages'))
        assert page['page'] == 0 and page['size'] == 10 and len(page['items']) <= 10
        for query in ('page=-1&size=10', 'page=0&size=0'):
            assert faculty.request(path + '?' + query)[0] == 400, 'Invalid pagination was accepted'

    company = {'username': PREFIX + 'company', 'password': PASSWORD, 'name': 'Example Company',
               'email': PREFIX + 'company@example.test', 'description': 'Example', 'address': 'Example Street', 'active': True}
    assert faculty.request('/api/faculty/companies', 'POST', company)[0] == 403, 'Company creation omitted CSRF'
    code, created_company = faculty.mutate('/api/faculty/companies', 'POST', company)
    assert code == 201 and created_company.get('id') and created_company.get('accountId'), 'Company creation failed'
    assert faculty.mutate('/api/faculty/companies', 'POST', company)[0] == 409, 'Duplicate company accepted'
    assert count_accounts('company') == 1, 'Duplicate company created another account'
    company_client = Client()
    assert company_client.login(company['username'], 'COMPANY') == 200, 'Created company cannot log in'
    company_path = '/api/faculty/companies/' + str(created_company['id']) + '/status'
    assert faculty.mutate(company_path, 'PATCH', {'active': False})[0] == 200, 'Company deactivation failed'
    assert company_client.request('/api/auth/me')[0] == 401, 'Company session was not revoked'
    assert Client().login(company['username'], 'COMPANY') == 401, 'Inactive company can log in'

    first = student('one')
    assert faculty.request('/api/faculty/students', 'POST', first)[0] == 403, 'Student creation omitted CSRF'
    code, created = faculty.mutate('/api/faculty/students', 'POST', first)
    assert code == 201 and created.get('id') and created.get('accountId') and created['username'] == first['username'] and created['active']
    student_path = '/api/faculty/students/' + str(created['id'])
    assert Client().login(first['username'], 'STUDENT') == 200, 'Created student cannot log in'
    code, found = faculty.request(student_path)
    assert code == 200 and found['indexNumber'] == first['indexNumber']
    updated = {key: first[key] for key in ('indexNumber', 'firstName', 'lastName', 'email')}
    updated['firstName'] = 'Updated'
    code, _ = faculty.mutate(student_path, 'PUT', updated)
    assert code == 200 and faculty.request(student_path)[1]['firstName'] == 'Updated', 'Student update failed'
    duplicate = student('duplicate', index=first['indexNumber'])
    assert faculty.mutate('/api/faculty/students', 'POST', duplicate)[0] == 409, 'Duplicate index accepted'
    assert count_accounts('duplicate') == 0, 'Duplicate created an orphan account'

    code, page = faculty.request('/api/faculty/students?page=0&size=10')
    assert code == 200 and page['totalElements'] >= 1 and page['totalPages'] == (page['totalElements'] + 9) // 10
    code, empty = faculty.request('/api/faculty/students?page=' + str(page['totalPages'] + 1) + '&size=10')
    assert code == 200 and empty['items'] == [] and empty['totalElements'] == page['totalElements']
    seed_id = sql("SELECT s.id FROM students s JOIN user_accounts a ON a.id=s.account_id WHERE a.username='student.demo'")
    assert seed_id, 'Seed student missing'
    seed_history = sql('SELECT count(*) FROM applications WHERE student_id=' + seed_id)
    assert int(seed_history) > 0, 'Seed student has no application history'
    assert faculty.mutate('/api/faculty/students/' + seed_id, 'DELETE', None)[0] == 409, 'Student with history was deleted'
    assert sql('SELECT count(*) FROM applications WHERE student_id=' + seed_id) == seed_history

    bad_first = student('badfirst')
    bad_first['email'] = 'not-an-email'
    expect_import_error(import_csv(faculty, [bad_first]), row=2)
    assert count_accounts('badfirst') == 0, 'Invalid row was imported'
    valid = student('invalidfirst')
    invalid = student('invalidsecond')
    invalid['email'] = 'not-an-email'
    expect_import_error(import_csv(faculty, [valid, invalid]), row=3)
    assert count_accounts('invalidfirst', 'invalidsecond') == 0, 'Invalid CSV partially imported'
    duplicate_a, duplicate_b = student('dupa'), student('dupb')
    duplicate_b['indexNumber'] = duplicate_a['indexNumber']
    expect_import_error(import_csv(faculty, [duplicate_a, duplicate_b]))
    assert count_accounts('dupa', 'dupb') == 0, 'Duplicate CSV partially imported'
    a, b = student('csvone'), student('csvtwo')
    a['firstName'] = 'Alex, Junior'
    code, imported = import_csv(faculty, [a, b], bom=True)
    assert code == 200 and imported['imported'] == 2 and imported['errors'] == [], 'Valid CSV import failed'
    assert count_accounts('csvone', 'csvtwo') == 2
    imported_name = sql("SELECT s.first_name FROM students s JOIN user_accounts a ON a.id=s.account_id WHERE a.username='" + a['username'] + "'")
    assert imported_name == a['firstName'], 'Quoted field not preserved'
    conflict = student('conflict')
    conflict['indexNumber'] = a['indexNumber']
    expect_import_error(import_csv(faculty, [student('conflictfirst'), conflict]))
    assert count_accounts('conflictfirst', 'conflict') == 0, 'Conflicting CSV partially imported'
    assert faculty.mutate(student_path, 'DELETE', None)[0] == 204, 'Student deletion failed'
    assert count_accounts('one') == 0 and faculty.request(student_path)[0] == 404, 'Deleted student or account remains'
    assert Client().login(first['username'], 'STUDENT') == 401, 'Deleted student can still log in'
    print('PASS: faculty role and CSRF checks, pagination, company lifecycle, student CRUD and history, atomic CSV import.')


if __name__ == '__main__':
    try:
        main()
    finally:
        cleanup()
