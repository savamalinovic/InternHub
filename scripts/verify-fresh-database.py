#!/usr/bin/env python3
"""Exercise startup migrations in a temporary schema of the local demonstration database."""
from pathlib import Path
import json
import socket
import subprocess
import time
import urllib.error
import urllib.request
import uuid

ROOT=Path(__file__).resolve().parent.parent
schema='cv_probe_'+uuid.uuid4().hex[:12]

def sql(statement):
    return subprocess.run(['docker','compose','exec','-T','database','psql','-U','internhub','-d','internhub','-v','ON_ERROR_STOP=1','-At'],input=statement,text=True,capture_output=True,check=True,cwd=ROOT).stdout.strip()

with socket.socket() as listener:
    listener.bind(('127.0.0.1',0));port=listener.getsockname()[1]
log_path=Path('/tmp')/(schema+'.log')
with log_path.open('w') as log:
    process=subprocess.Popen(['java','-jar','backend/target/internhub-backend.jar',
      '--server.address=127.0.0.1','--server.port='+str(port),
      '--spring.datasource.url=jdbc:postgresql://localhost:5432/internhub?currentSchema='+schema,
      '--spring.datasource.username=internhub','--spring.datasource.password=internhub_dev',
      '--spring.profiles.active=dev','--spring.flyway.schemas='+schema,'--spring.flyway.default-schema='+schema],cwd=ROOT,stdout=log,stderr=subprocess.STDOUT)
    try:
        for attempt in range(40):
            if process.poll() is not None: raise AssertionError('Fresh startup failed; inspect '+str(log_path))
            try:
                with urllib.request.urlopen('http://localhost:'+str(port)+'/api/system/status',timeout=1) as response:
                    assert json.load(response)['database']=='UP';break
            except (urllib.error.URLError,TimeoutError): time.sleep(.5)
        else: raise AssertionError('Fresh startup timed out; inspect '+str(log_path))
        assert sql(f'SELECT count(*) FROM {schema}.flyway_schema_history WHERE success AND version IS NOT NULL;')=='6'
        assert sql(f'SELECT count(*) FROM {schema}.user_accounts;')=='4'
        assert sql(f'SELECT first_name FROM {schema}.cv_profiles;')=='Ana'
        assert sql(f'SELECT type FROM {schema}.cv_education;')=='EDUCATION'
        assert sql(f"SELECT count(*) FROM pg_indexes WHERE schemaname='{schema}' AND indexname='idx_applications_student_history';")=='1'
        assert sql(f'SELECT min(credential_version) FROM {schema}.user_accounts;')=='0'
        assert sql(f"SELECT count(*) FROM pg_indexes WHERE schemaname='{schema}' AND indexname='uq_recommendation_cache';")=='1'
        print('PASS: empty-schema startup applies V1–V6 and preserves demo data, CV defaults, history indexes, credential versions and recommendation cache uniqueness.')
    finally:
        process.terminate()
        try: process.wait(timeout=10)
        except subprocess.TimeoutExpired: process.kill();process.wait()
        sql('DROP SCHEMA IF EXISTS '+schema+' CASCADE;')
