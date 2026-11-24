#!/usr/bin/env python3
"""Verify recommendation persistence/failures using an explicit local model fixture."""
import concurrent.futures
import copy
import datetime as dt
import json
import urllib.parse
import uuid
from recommendation_test_support import Client, PASSWORD, cleanup, model_server, sql, verification_backend

PREFIX = 'rc' + uuid.uuid4().hex[:14]


def main(base, model):
    faculty, student, other_student, company = (Client(base) for _ in range(4))
    assert faculty.login('faculty.demo', 'FACULTY', 'InternHub123!') == 200
    for suffix, client in [('s', student), ('t', other_student)]:
        assert faculty.mutate('/api/faculty/students', 'POST', {'username': PREFIX + suffix, 'password': PASSWORD, 'indexNumber': PREFIX + suffix,
            'firstName': 'PRIVATE_REGISTRY_NAME', 'lastName': suffix, 'email': PREFIX + suffix + '@example.test'})[0] == 201
        assert client.login(PREFIX + suffix, 'STUDENT') == 200
    assert faculty.mutate('/api/faculty/companies', 'POST', {'username': PREFIX + 'c', 'password': PASSWORD, 'name': PREFIX + ' Company',
        'email': PREFIX + 'c@example.test', 'active': True})[0] == 201
    assert company.login(PREFIX + 'c', 'COMPANY') == 200
    root = '/api/student/recommendations'
    code, response = student.request(root)
    assert code == 200 and response['status'] == 'CV_REQUIRED'
    assert student.mutate(root, 'POST', {})[0] == 409
    assert Client(base).request(root)[0] == 401
    assert faculty.request(root)[0] == company.request(root)[0] == 403
    assert student.request(root, 'POST', {})[0] == 403
    cv = {'firstName': 'PRIVATE_CV_NAME', 'lastName': 'PRIVATE_CV_SURNAME', 'email': PREFIX + 'private@example.test',
          'phone': 'PRIVATE_PHONE', 'address': 'PRIVATE_ADDRESS', 'summary': 'Java and SQL development. <script>literal</script>',
          'revision': 0, 'education': [{'type': 'EDUCATION', 'institution': 'Test university', 'qualification': 'Software engineering',
              'description': 'Web systems', 'startDate': '2023-10-01', 'endDate': None}], 'experience': [],
          'skills': [{'name': PREFIX + ' Java', 'description': 'REST development'}], 'interests': ['Distributed systems']}
    code, saved_cv = student.mutate('/api/student/cv', 'PUT', cv)
    assert code == 200
    today = dt.date.today()
    internships = []
    for index in range(12):
        status = 'DRAFT' if index == 10 else 'CLOSED' if index == 11 else 'PUBLISHED'
        code, item = company.mutate('/api/company/internships', 'POST', {'title': PREFIX + f' Practice {index}' + (' %_' if index == 0 else ''),
            'description': 'Learn Java with accessible web systems. ' + str(index), 'requirements': 'Basic SQL', 'status': status,
            'startDate': (today + dt.timedelta(days=1)).isoformat(), 'endDate': (today + dt.timedelta(days=40)).isoformat(),
            'technologies': [PREFIX + ' Java']})
        assert code == 201
        internships.append(item)
    scores = {item['id']: (0.99 - index * .01 if index < 10 else 1.0) for index, item in enumerate(internships)}
    model.reset(scores=scores)
    assert student.request(root)[1]['status'] == 'MISSING'
    code, generated = student.mutate(root, 'POST', {})
    assert code == 200 and generated['status'] == 'READY', (code, generated)
    assert generated['totalElements'] == 5
    assert 'no-store' in student.headers.get('Cache-Control', '')
    with model.lock:
        requests = copy.deepcopy(model.requests)
    ids = [item['id'] for request in requests for item in json.loads(request['messages'][-1]['content'])['internships']]
    all_ids = {int(item) for item in sql('SELECT id FROM internships;').splitlines()}
    assert len(ids) == len(set(ids)) and set(ids) == all_ids, 'AI did not receive the complete catalog exactly once'
    prompt = json.dumps(requests, ensure_ascii=False)
    for private in ['PRIVATE_REGISTRY_NAME', 'PRIVATE_CV_NAME', 'PRIVATE_CV_SURNAME', 'PRIVATE_PHONE', 'PRIVATE_ADDRESS', cv['email'], PREFIX + 's@example.test']:
        assert private not in prompt, 'Unnecessary identity/contact data sent to model'
    for expected in ['Test university', 'Software engineering', 'REST development', 'Distributed systems']:
        assert expected in prompt
    code, page = student.request(root + '?size=5')
    assert code == 200 and [item['internshipId'] for item in page['items']] == [item['id'] for item in internships[:5]]
    assert all(0 <= item['score'] <= 1 and item['explanation'] for item in page['items'])
    page2 = student.request(root + '?page=1&size=3')[1]
    assert page2['totalPages'] == 2 and len(page2['items']) == 2
    assert student.request(root + '?q=' + urllib.parse.quote('%_'))[1]['totalElements'] == 1
    assert student.request(root + '?q=' + urllib.parse.quote("' OR 1=1 --"))[1]['totalElements'] == 0
    for query in ['page=-1', 'size=0', 'size=6', 'q=' + 'x' * 101]:
        assert student.request(root + '?' + query)[0] == 400
    before_calls = len(model.requests)
    assert student.mutate(root, 'POST', {})[0] == 200
    assert len(model.requests) == before_calls, 'Current cache performed another model call'
    assert other_student.request(root)[1]['status'] == 'CV_REQUIRED'
    assert other_student.mutate(root, 'POST', {'studentId': saved_cv['studentId']})[0] == 409
    count_runs = lambda: int(sql("SELECT count(*) FROM recommendation_runs WHERE student_id=" + str(saved_cv['studentId']) + ';'))
    assert count_runs() == 1

    def invalidate(summary):
        nonlocal saved_cv
        payload = {**cv, 'summary': summary, 'revision': saved_cv['revision']}
        code, saved_cv = student.mutate('/api/student/cv', 'PUT', payload)
        assert code == 200
        stale = student.request(root)[1]
        assert stale['status'] == 'STALE' and stale['items'] == []

    # Each failure must leave the previously committed run untouched.
    for mode, expected_status in [('rate', 429), ('auth', 503), ('malformed', 502), ('missing', 502), ('duplicate', 502),
                                  ('foreign', 502), ('range', 502), ('large', 502), ('slow', 504)]:
        invalidate('Updated Java profile for ' + mode)
        model.reset(mode=mode, scores=scores)
        code, error = student.mutate(root, 'POST', {})
        assert code == expected_status, (mode, code, error)
        assert error['code'] and 'PRIVATE_UPSTREAM_DIAGNOSTIC' not in json.dumps(error) and 'local-test-key' not in json.dumps(error)
        if mode == 'rate':
            assert int(student.headers.get('Retry-After', '0')) > 0
        assert count_runs() == 1, 'Failed generation persisted a partial result'
    model.reset(scores=scores, fail_after=1)
    assert student.mutate(root, 'POST', {})[0] == 502
    assert count_runs() == 1, 'Later failed batch left a partial run'

    # A concurrent request is rejected, and changing the CV during inference invalidates the result.
    concurrent_student = Client(base)
    assert concurrent_student.login(PREFIX + 's', 'STUDENT') == 200
    model.reset(mode='paused', scores=scores)
    token = concurrent_student.token()
    with concurrent.futures.ThreadPoolExecutor(max_workers=1) as pool:
        future = pool.submit(concurrent_student.request, root, 'POST', {}, token)
        try:
            assert model.entered.wait(3), 'Generation did not reach model'
            code, busy = student.mutate(root, 'POST', {})
            assert code == 409 and busy['code'] == 'GENERATION_IN_PROGRESS'
            invalidate('CV changed while model was working')
        finally:
            model.release.set()
        code, result = future.result(timeout=15)
        assert code == 409, (code, result)
    assert count_runs() == 1
    model.reset(scores=scores)
    assert student.mutate(root, 'POST', {})[0] == 200
    assert count_runs() == 2
    # Closing an advertisement invalidates the cache and excludes it from the next ranking.
    target = internships[0]
    assert company.mutate('/api/company/internships/' + str(target['id']), 'PUT', {**target, 'status': 'CLOSED'})[0] == 200
    assert student.request(root)[1]['status'] == 'STALE'
    model.reset(scores=scores)
    assert student.mutate(root, 'POST', {})[0] == 200
    assert target['id'] not in {item['internshipId'] for item in student.request(root + '?size=5')[1]['items']}
    assert len(model.requests) > 1, 'Catalog fixture did not exercise batching'
    print('PASS: full-catalog batching, minimized CV text, persisted top-five ranking, cache/search/pagination, source invalidation, roles/CSRF, provider faults/quotas/timeouts, concurrency and atomic all-or-nothing results.')


if __name__ == '__main__':
    try:
        with model_server() as (model, port):
            with verification_backend(port) as base:
                main(base, model)
    finally:
        cleanup(PREFIX)
