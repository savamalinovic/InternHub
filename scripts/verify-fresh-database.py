#!/usr/bin/env python3
"""Verify isolated development and schema-only startup in temporary PostgreSQL schemas."""
from pathlib import Path
import json
import socket
import subprocess
import time
import urllib.error
import urllib.request
import uuid

ROOT = Path(__file__).resolve().parent.parent


def sql(statement):
    return subprocess.run(
        ['docker', 'compose', 'exec', '-T', 'database', 'psql', '-U', 'internhub',
         '-d', 'internhub', '-v', 'ON_ERROR_STOP=1', '-At'],
        input=statement, text=True, capture_output=True, check=True, cwd=ROOT).stdout.strip()


def verify(profile):
    schema = 'startup_probe_' + uuid.uuid4().hex[:12]
    with socket.socket() as listener:
        listener.bind(('127.0.0.1', 0))
        port = listener.getsockname()[1]
    log_path = Path('/tmp') / (schema + '.log')
    with log_path.open('w') as log:
        process = subprocess.Popen([
            'java', '-jar', 'backend/target/internhub-backend.jar',
            '--server.address=127.0.0.1', '--server.port=' + str(port),
            '--spring.config.import=', '--internhub.ai.enabled=false',
            '--spring.datasource.url=jdbc:postgresql://localhost:5432/internhub?currentSchema=' + schema,
            '--spring.datasource.username=internhub', '--spring.datasource.password=internhub_dev',
            '--spring.profiles.active=' + profile, '--spring.flyway.schemas=' + schema,
            '--spring.flyway.default-schema=' + schema],
            cwd=ROOT, stdout=log, stderr=subprocess.STDOUT)
        try:
            for attempt in range(60):
                if process.poll() is not None:
                    raise AssertionError('Fresh startup failed; inspect ' + str(log_path))
                try:
                    with urllib.request.urlopen('http://localhost:' + str(port) + '/api/system/status', timeout=1) as response:
                        assert json.load(response)['database'] == 'UP'
                        break
                except (urllib.error.URLError, TimeoutError):
                    time.sleep(.5)
            else:
                raise AssertionError('Fresh startup timed out; inspect ' + str(log_path))

            expected_versions = '1,2,3,4,5,6,7' if profile == 'dev' else '1,3,4,5,6'
            assert sql(f"SELECT string_agg(version, ',' ORDER BY installed_rank) FROM {schema}.flyway_schema_history WHERE success AND version IS NOT NULL;") == expected_versions
            for index in ('idx_applications_student_history', 'uq_recommendation_cache'):
                assert sql(f"SELECT count(*) FROM pg_indexes WHERE schemaname='{schema}' AND indexname='{index}';") == '1'
            assert sql(f"SELECT count(*) FROM information_schema.triggers WHERE trigger_schema='{schema}';") == '0'
            assert sql(f"SELECT count(*) FROM information_schema.routines WHERE routine_schema='{schema}';") == '0'
            if profile == 'dev':
                assert sql(f'SELECT count(*) FROM {schema}.user_accounts;') == '4'
                assert sql(f'SELECT first_name FROM {schema}.cv_profiles;') == 'Ana'
                assert sql(f'SELECT type FROM {schema}.cv_education;') == 'EDUCATION'
                assert sql(f'SELECT min(credential_version) FROM {schema}.user_accounts;') == '0'
                assert sql(f'SELECT count(DISTINCT status) FROM {schema}.applications;') == '3'
                assert sql(f'SELECT count(*) FROM {schema}.weekly_entries;') == '2'
                assert sql(f"SELECT diary_revision FROM {schema}.applications WHERE status='ACCEPTED';") == '2'
                assert sql(f'SELECT count(*) FROM {schema}.weekly_entries e JOIN {schema}.applications a ON a.id=e.application_id JOIN {schema}.internships i ON i.id=a.internship_id WHERE EXTRACT(ISODOW FROM e.week_start)=1 AND e.week_start<=i.end_date AND e.week_start+6>=i.start_date AND e.revision<=a.diary_revision;') == '2'
                for table in ('company_evaluations', 'faculty_evaluations'):
                    assert sql(f'SELECT count(*) FROM {schema}.{table} WHERE grade=9 AND revision=1;') == '1'
                print('PASS: fresh dev startup applies V1–V7, four accounts, three application statuses, CV, two valid diary weeks and independent evaluations.')
                # Reapply the seed SQL to a used fixture: no edited content may be replaced.
                sql(f"DELETE FROM {schema}.weekly_entries WHERE revision=2; UPDATE {schema}.weekly_entries SET activities='Preserve existing student work'; UPDATE {schema}.company_evaluations SET feedback='Preserve existing company feedback'; UPDATE {schema}.faculty_evaluations SET grade=8;")
                demo_migration = (ROOT / 'backend/src/main/resources/db/devdata/V7__complete_demo_tracking.sql').read_text()
                sql('SET search_path TO ' + schema + ';\n' + demo_migration)
                assert sql(f'SELECT count(*) FROM {schema}.weekly_entries;') == '1'
                assert sql(f'SELECT activities FROM {schema}.weekly_entries;') == 'Preserve existing student work'
                assert sql(f'SELECT feedback FROM {schema}.company_evaluations;') == 'Preserve existing company feedback'
                assert sql(f'SELECT grade FROM {schema}.faculty_evaluations;') == '8'
                assert sql(f"SELECT diary_revision FROM {schema}.applications WHERE status='ACCEPTED';") == '2'
                print('PASS: development tracking seed preserves an existing diary, its revision and edited company/faculty evaluations.')
            else:
                for table in ('user_accounts', 'students', 'companies', 'internships', 'weekly_entries',
                              'company_evaluations', 'faculty_evaluations', 'recommendation_runs'):
                    assert sql(f'SELECT count(*) FROM {schema}.{table};') == '0'
                print('PASS: fresh non-dev startup applies schema migrations only, with no demonstration accounts or data; indexes and absence of custom database logic verified.')
        finally:
            process.terminate()
            try:
                process.wait(timeout=10)
            except subprocess.TimeoutExpired:
                process.kill()
                process.wait()
            sql('DROP SCHEMA IF EXISTS ' + schema + ' CASCADE;')


if __name__ == '__main__':
    verify('dev')
    verify('production')
