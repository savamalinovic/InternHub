#!/usr/bin/env python3
"""Verify internship APIs and RSS against the running local development stack."""
import datetime as dt
import email.utils
import html
import http.cookiejar
import json
import subprocess
import urllib.error
import urllib.request
import uuid
import xml.etree.ElementTree as ET
from pathlib import Path

ROOT = Path(__file__).resolve().parent.parent
BASE = 'http://localhost:8080'
PREFIX = 'it' + uuid.uuid4().hex[:16]
PASSWORD = 'InternshipTest123!'


class Client:
    def __init__(self):
        self.opener = urllib.request.build_opener(urllib.request.HTTPCookieProcessor(http.cookiejar.CookieJar()))

    def request(self, path, method='GET', data=None, headers=None, raw=False):
        headers = dict(headers or {})
        if isinstance(data, dict):
            data = json.dumps(data).encode()
            headers['Content-Type'] = 'application/json'
        try:
            response = self.opener.open(urllib.request.Request(BASE + path, data=data, headers=headers, method=method), timeout=15)
        except urllib.error.HTTPError as exc:
            response = exc
        body = response.read()
        if raw:
            return response.status, body
        try:
            return response.status, json.loads(body) if body else None
        except (ValueError, UnicodeDecodeError):
            return response.status, None

    def token(self):
        code, body = self.request('/api/auth/csrf')
        assert code == 200, 'CSRF token unavailable'
        return {body['headerName']: body['token']}

    def login(self, username, role, password=PASSWORD):
        return self.request('/api/auth/login', 'POST', {'username': username, 'password': password, 'role': role}, self.token())[0]

    def mutate(self, path, method, data=None):
        return self.request(path, method, data, self.token())


def sql(query):
    result = subprocess.run(['docker', 'compose', 'exec', '-T', 'database', 'psql', '-U', 'internhub', '-d', 'internhub', '-v', 'ON_ERROR_STOP=1', '-At', '-c', query], cwd=ROOT, check=True, capture_output=True, text=True)
    return result.stdout.strip()


def cleanup(original_ids):
    # UUID-derived prefix and integer IDs are generated locally, not from API responses.
    accounts = "SELECT id FROM user_accounts WHERE username LIKE '" + PREFIX + "%'"
    companies = 'SELECT id FROM companies WHERE account_id IN (' + accounts + ')'
    internships = 'SELECT id FROM internships WHERE company_id IN (' + companies + ')'
    original = ','.join(str(i) for i in original_ids) or '0'
    sql('BEGIN; DELETE FROM internship_technologies WHERE internship_id IN (' + internships + '); '
        'DELETE FROM internships WHERE id IN (' + internships + '); '
        'DELETE FROM companies WHERE id IN (' + companies + '); '
        'DELETE FROM user_accounts WHERE id IN (' + accounts + '); '
        "DELETE FROM technologies WHERE name LIKE '" + PREFIX + "%' AND id NOT IN (" + original + ') '
        'AND NOT EXISTS (SELECT 1 FROM internship_technologies it WHERE it.technology_id=technologies.id); COMMIT;')


def pages(client, path):
    result = []
    page = 0
    while True:
        code, data = client.request(path + '?page=' + str(page) + '&size=50')
        assert code == 200 and all(k in data for k in ('items', 'page', 'size', 'totalElements', 'totalPages')), 'Invalid page'
        result.extend(data['items'])
        page += 1
        if page >= data['totalPages']:
            return result


def main():
    faculty, student, seed = Client(), Client(), Client()
    assert faculty.login('faculty.demo', 'FACULTY', 'InternHub123!') == 200
    assert student.login('student.demo', 'STUDENT', 'InternHub123!') == 200
    assert seed.login('company.demo', 'COMPANY', 'InternHub123!') == 200
    companies, clients = [], []
    for suffix in ('a', 'b'):
        data = {'username': PREFIX + suffix, 'password': PASSWORD, 'name': PREFIX + suffix,
                'email': PREFIX + suffix + '@example.test', 'description': 'Test', 'address': 'Test', 'active': True}
        code, company = faculty.mutate('/api/faculty/companies', 'POST', data)
        assert code == 201, 'Company creation failed'
        client = Client()
        assert client.login(data['username'], 'COMPANY') == 200
        companies.append(company)
        clients.append(client)
    a, b = clients
    root = '/api/company/internships'
    today = dt.date.today()
    def payload(status, title, past=False):
        start = today + dt.timedelta(days=-30 if past else 1)
        end = today + dt.timedelta(days=-1 if past else 30)
        return {'title': title, 'description': 'Description <tag> & "quotes"', 'requirements': 'Requirements',
                'startDate': start.isoformat(), 'endDate': end.isoformat(), 'status': status,
                'technologies': [PREFIX + 'tech<&"']}
    def create(client, data):
        code, item = client.mutate(root, 'POST', data)
        assert code == 201 and item['id'], 'Internship creation failed'
        return item
    published_data = payload('PUBLISHED', PREFIX + ' Published <& "quoted"')
    published_data['companyId'] = companies[1]['id']
    pub = create(a, published_data)
    assert pub['companyId'] == companies[0]['id'], 'Body company ID was trusted'
    created = [pub]
    for status in ('DRAFT', 'CLOSED', 'ARCHIVED'):
        created.append(create(a, payload(status, PREFIX + status)))
    past = create(a, payload('PUBLISHED', PREFIX + 'past', True))
    other = create(b, payload('PUBLISHED', PREFIX + 'other'))
    created.extend([past, other])
    path = root + '/' + str(pub['id'])
    code, before = a.request(path)
    assert code == 200 and before['title'] == published_data['title']
    update = payload('PUBLISHED', PREFIX + ' Updated <& "quoted"')
    update['technologies'] = [PREFIX + 'new<&"']
    update['revision'] = before['revision']
    code, updated = a.mutate(path, 'PUT', update)
    assert code == 200 and updated['revision'] > before['revision'] and updated['technologies'] == update['technologies']
    assert all(updated[k] == update[k] for k in ('title', 'description', 'requirements', 'startDate', 'endDate', 'status'))
    assert a.mutate(path, 'PUT', update)[0] == 409 and a.request(path)[1] == updated, 'Stale update changed internship'
    bad = payload('DRAFT', PREFIX + 'invalid')
    bad['startDate'], bad['endDate'] = bad['endDate'], bad['startDate']
    bad['technologies'] = [PREFIX + 'invalidtech']
    assert a.mutate(root, 'POST', bad)[0] == 400
    bad['title'] = ''
    assert a.mutate(root, 'POST', bad)[0] == 400
    assert not sql("SELECT id FROM technologies WHERE name='" + PREFIX + "invalidtech'"), 'Invalid request left technology'
    assert a.request(root, 'POST', payload('DRAFT', PREFIX + 'csrf'))[0] == 403
    for client, foreign in ((a, other), (b, pub)):
        foreign_path = root + '/' + str(foreign['id'])
        assert client.request(foreign_path)[0] == 404
        assert client.mutate(foreign_path, 'PUT', {**payload('DRAFT', 'Foreign'), 'revision': foreign['revision']})[0] == 404
        assert client.mutate(foreign_path, 'DELETE')[0] == 404
    assert {x['id'] for x in pages(a, root)}.isdisjoint({other['id']})
    for client in (faculty, student):
        assert client.request(root)[0] == 403 and client.request(path)[0] == 403
        assert client.mutate(root, 'POST', payload('DRAFT', 'Wrong role'))[0] == 403
        assert client.mutate(path, 'PUT', {**update, 'revision': updated['revision']})[0] == 403
        assert client.mutate(path, 'DELETE')[0] == 403
    for client in (a, student):
        assert client.request('/api/faculty/internships')[0] == 403
        assert client.request('/api/faculty/internships/' + str(pub['id']))[0] == 403
    listed = {x['id'] for x in pages(faculty, '/api/faculty/internships')}
    assert {x['id'] for x in created} <= listed
    assert faculty.request('/api/faculty/internships/' + str(pub['id']))[1]['title'] == update['title']
    for item in created:
        code, _ = Client().request('/api/public/internships/' + str(item['id']))
        assert code == (200 if item['id'] in (pub['id'], other['id']) else 404), 'Public eligibility mismatch'
    code, xml = Client().request('/rss/internships.xml', raw=True)
    assert code == 200
    feed = ET.fromstring(xml)
    assert feed.tag == 'rss' and feed.get('version') == '2.0'
    entries = feed.findall('./channel/item')
    entry = next((e for e in entries if e.findtext('title') == update['title']), None)
    assert entry is not None and entry.findtext('link') and entry.findtext('guid') and email.utils.parsedate_to_datetime(entry.findtext('pubDate'))
    description = entry.find('description')
    assert description is not None and len(description) == 0 and '<tag>' in html.unescape(description.text or '')
    titles = {e.findtext('title') for e in entries}
    assert not any(x['title'] in titles for x in created[1:-1]), 'Ineligible RSS item present'
    status_path = '/api/faculty/companies/' + str(companies[0]['id']) + '/status'
    assert faculty.mutate(status_path, 'PATCH', {'active': False})[0] == 200
    assert a.request('/api/auth/me')[0] == 401
    assert Client().request('/api/public/internships/' + str(pub['id']))[0] == 404
    assert pub['id'] in {x['id'] for x in pages(faculty, '/api/faculty/internships')}
    _, xml = Client().request('/rss/internships.xml', raw=True)
    assert update['title'] not in {e.findtext('title') for e in ET.fromstring(xml).findall('./channel/item')}
    assert faculty.mutate(status_path, 'PATCH', {'active': True})[0] == 200
    assert a.login(PREFIX + 'a', 'COMPANY') == 200
    seed_id = sql("SELECT i.id FROM internships i JOIN companies c ON c.id=i.company_id JOIN user_accounts u ON u.id=c.account_id WHERE u.username='company.demo' AND EXISTS (SELECT 1 FROM applications a WHERE a.internship_id=i.id) LIMIT 1")
    assert seed_id, 'Seed internship with history missing'
    seed_path = root + '/' + seed_id
    code, seed_before = seed.request(seed_path)
    assert code == 200 and seed.mutate(seed_path, 'DELETE')[0] == 409 and seed.request(seed_path)[1] == seed_before
    assert a.mutate(path, 'DELETE')[0] == 204 and a.request(path)[0] == 404
    print('PASS: internship ownership, validation, revision, faculty visibility, public eligibility, RSS and deletion checks.')


if __name__ == '__main__':
    original_ids = {int(value) for value in sql('SELECT id FROM technologies').splitlines()}
    try:
        main()
    finally:
        cleanup(original_ids)
