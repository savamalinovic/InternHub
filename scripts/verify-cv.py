#!/usr/bin/env python3
"""Check private CV/photo/PDF workflows against local development data.

Test-only dependencies: pypdf and Pillow. Temporary accounts are removed afterwards.
"""
import copy
import http.cookiejar
import io
import json
import subprocess
import urllib.error
import urllib.request
import uuid
from pathlib import Path
from PIL import Image, PngImagePlugin
from pypdf import PdfReader

ROOT=Path(__file__).resolve().parent.parent
BASE='http://localhost:8080'
PREFIX='cv'+uuid.uuid4().hex[:14]
PASSWORD='CvStudent123!'

class Client:
    def __init__(self):
        self.opener=urllib.request.build_opener(urllib.request.HTTPCookieProcessor(http.cookiejar.CookieJar()))
        self.headers=None
    def request(self,path,method='GET',data=None,headers=None,raw=False):
        headers=dict(headers or {})
        if isinstance(data,dict):
            data=json.dumps(data).encode();headers['Content-Type']='application/json'
        try: res=self.opener.open(urllib.request.Request(BASE+path,data=data,headers=headers,method=method),timeout=40)
        except urllib.error.HTTPError as error: res=error
        self.headers=res.headers;body=res.read()
        return res.status, body if raw else json.loads(body) if body else None
    def token(self):
        code,body=self.request('/api/auth/csrf');assert code==200
        return {body['headerName']:body['token']}
    def mutate(self,path,method,data=None):return self.request(path,method,data,self.token())
    def login(self,user,role,password=PASSWORD):return self.mutate('/api/auth/login','POST',{'username':user,'password':password,'role':role})[0]
    def photo(self,data,revision,mime='image/png'):
        boundary='CvTest'+uuid.uuid4().hex
        body=(f'--{boundary}\r\nContent-Disposition: form-data; name="revision"\r\n\r\n{revision}\r\n--{boundary}\r\nContent-Disposition: form-data; name="photo"; filename="photo.png"\r\nContent-Type: {mime}\r\n\r\n').encode()+data+f'\r\n--{boundary}--\r\n'.encode()
        return self.request('/api/student/cv/photo','POST',body,{**self.token(),'Content-Type':'multipart/form-data; boundary='+boundary})

def sql(statement):
    return subprocess.run(['docker','compose','exec','-T','database','psql','-U','internhub','-d','internhub','-v','ON_ERROR_STOP=1','-At'],input=statement,text=True,capture_output=True,check=True,cwd=ROOT).stdout.strip()

def cleanup():
    accounts=f"SELECT id FROM user_accounts WHERE LEFT(username,{len(PREFIX)})='{PREFIX}'"
    students='SELECT id FROM students WHERE account_id IN ('+accounts+')'
    companies='SELECT id FROM companies WHERE account_id IN ('+accounts+')'
    sql('BEGIN; DELETE FROM applications WHERE student_id IN ('+students+'); DELETE FROM cv_profiles WHERE student_id IN ('+students+'); DELETE FROM students WHERE account_id IN ('+accounts+'); DELETE FROM internships WHERE company_id IN ('+companies+'); DELETE FROM companies WHERE account_id IN ('+accounts+'); DELETE FROM user_accounts WHERE id IN ('+accounts+'); '+f"DELETE FROM skills WHERE LEFT(name,{len(PREFIX)})='{PREFIX}' AND NOT EXISTS(SELECT 1 FROM cv_skills WHERE skill_id=skills.id); DELETE FROM technologies WHERE LEFT(name,{len(PREFIX)})='{PREFIX}' AND NOT EXISTS(SELECT 1 FROM internship_technologies WHERE technology_id=technologies.id); COMMIT;")

def main():
    faculty=Client();assert faculty.login('faculty.demo','FACULTY','InternHub123!')==200
    profiles=[]
    for suffix in ['a','b']:
        code,student=faculty.mutate('/api/faculty/students','POST',{'username':PREFIX+suffix,'password':PASSWORD,'indexNumber':PREFIX+suffix,'firstName':'Registry','lastName':'Student','email':PREFIX+suffix+'@example.test'})
        assert code==201;profiles.append(student)
    for suffix in ['ca','cb']:
        assert faculty.mutate('/api/faculty/companies','POST',{'username':PREFIX+suffix,'password':PASSWORD,'name':PREFIX+suffix,'email':PREFIX+suffix+'@example.test','active':True})[0]==201
    a,b,ca,cb=Client(),Client(),Client(),Client()
    assert a.login(PREFIX+'a','STUDENT')==b.login(PREFIX+'b','STUDENT')==200
    assert ca.login(PREFIX+'ca','COMPANY')==cb.login(PREFIX+'cb','COMPANY')==200
    code,prefill=a.request('/api/student/cv');assert code==200 and prefill['revision']==0 and prefill['studentId']==profiles[0]['id']
    assert a.request('/api/student/cv.pdf',raw=True)[0]==404
    payload={'firstName':'Đorđe','lastName':'Čović Живковић','email':'cv.'+PREFIX+'@example.test','phone':'+387 65 123 456','address':'Banja Luka','summary':'ČĆŽŠĐ čćžšđ — Софтверски инжењер. <script>literal text</script>','revision':0,
      'education':[{'type':'EDUCATION','institution':'Faculty of Electrical Engineering','qualification':'Software Engineering','description':'Web systems','startDate':'2023-10-01','endDate':None},{'type':'TRAINING','institution':'Training Centre','qualification':'Web course','description':'Java and SQL','startDate':'2024-02-01','endDate':'2024-03-01'}],
      'experience':[{'type':'WORK','organization':'Test Organization','position':'Developer','description':'Development work','startDate':'2024-04-01','endDate':None},{'type':'INTERNSHIP','organization':'Test Internship','position':'Intern','description':'Practice','startDate':'2023-07-01','endDate':'2023-08-01'}],
      'skills':[{'name':PREFIX+' Java','description':'Backend development'},{'name':PREFIX+' English','description':'B2'}], 'interests':['Distributed systems','Accessible interfaces']}
    code,cv=a.mutate('/api/student/cv','PUT',payload);assert code==200 and cv['revision']==1
    assert cv['firstName']=='Đorđe' and len(cv['education'])==len(cv['experience'])==2
    assert faculty.request('/api/faculty/students/'+str(profiles[0]['id']))[1]['firstName']=='Registry'
    assert a.mutate('/api/student/cv','PUT',payload)[0]==409
    bad=copy.deepcopy(payload);bad['revision']=cv['revision'];bad['education'][0]['endDate']='2020-01-01'
    assert a.mutate('/api/student/cv','PUT',bad)[0]==400
    assert a.request('/api/student/cv')[1]==cv
    assert b.request('/api/student/cv')[1]['studentId']==profiles[1]['id']
    assert Client().request('/api/student/cv')[0]==401
    assert faculty.request('/api/student/cv')[0]==ca.request('/api/student/cv')[0]==403
    image=Image.new('RGB',(80,100),(24,91,77));png=io.BytesIO();metadata=PngImagePlugin.PngInfo();metadata.add_text('Comment','INTERNHUB_TEST_METADATA');image.save(png,format='PNG',pnginfo=metadata)
    Path('/tmp/internhub-cv-photo.png').write_bytes(png.getvalue())
    assert a.photo(b'<svg xmlns="http://www.w3.org/2000/svg"/>',cv['revision'])[0]==400
    assert a.photo(b'not an image',cv['revision'])[0]==400
    wide=io.BytesIO();Image.new('RGB',(2049,1)).save(wide,format='PNG')
    assert a.photo(wide.getvalue(),cv['revision'])[0]==400
    code,photo_cv=a.photo(png.getvalue(),cv['revision']);assert code==200 and photo_cv['hasPhoto'] and photo_cv['revision']>cv['revision']
    code,photo=a.request('/api/student/cv/photo',raw=True);assert code==200 and photo.startswith(b'\x89PNG') and b'INTERNHUB_TEST_METADATA' not in photo
    assert 'image/png' in a.headers.get('Content-Type','') and 'no-store' in a.headers.get('Cache-Control','')
    assert a.mutate('/api/student/cv/photo?revision='+str(cv['revision']),'DELETE')[0]==409
    assert a.mutate('/api/student/cv/photo?revision='+str(photo_cv['revision']),'DELETE')[0]==200
    assert a.request('/api/student/cv/photo',raw=True)[0]==404
    latest=a.request('/api/student/cv')[1];jpeg=io.BytesIO();image.save(jpeg,format='JPEG')
    code,latest=a.photo(jpeg.getvalue(),latest['revision'],mime='image/jpeg');assert code==200 and latest['hasPhoto']
    assert a.request('/api/student/cv/photo',raw=True)[0]==200
    assert 'image/jpeg' in a.headers.get('Content-Type','')
    code,internship=ca.mutate('/api/company/internships','POST',{'title':PREFIX,'description':'CV authorization fixture','requirements':'','startDate':'2090-01-01','endDate':'2090-02-01','status':'PUBLISHED','technologies':[PREFIX+' Java']});assert code==201
    application_id=sql(f"INSERT INTO applications(student_id,internship_id,status) VALUES({profiles[0]['id']},{internship['id']},'PENDING') RETURNING id;").splitlines()[0]
    company_cv='/api/company/applications/'+application_id+'/cv'
    for status in ['PENDING','ACCEPTED','REJECTED']:
        sql(f"UPDATE applications SET status='{status}' WHERE id={application_id};")
        assert ca.request(company_cv)[0]==200
    assert cb.request(company_cv)[0]==404
    assert b.request(company_cv)[0]==faculty.request(company_cv)[0]==403
    assert cb.request(company_cv+'/photo',raw=True)[0]==404
    assert cb.request(company_cv+'.pdf',raw=True)[0]==404
    candidates=ca.request('/api/company/internships/'+str(internship['id'])+'/candidates')[1]
    assert str(candidates['items'][0]['applicationId'])==application_id and candidates['items'][0]['hasCv']
    assert cb.request('/api/company/internships/'+str(internship['id'])+'/candidates')[0]==404
    code,pdf=a.request('/api/student/cv.pdf',raw=True);assert code==200 and pdf.startswith(b'%PDF-')
    assert 'application/pdf' in a.headers.get('Content-Type','') and 'attachment' in a.headers.get('Content-Disposition','')
    assert 'no-store' in a.headers.get('Cache-Control','')
    document=PdfReader(io.BytesIO(pdf));text='\n'.join(page.extract_text() for page in document.pages)
    for expected in ['Đorđe','Čović','Живковић','ČĆŽŠĐ','Софтверски','Web course','Development work','Accessible interfaces']:
        assert expected in text, 'PDF missing expected CV content: '+expected
    assert any('/XObject' in page['/Resources'] for page in document.pages), 'PDF missing photograph'
    Path('/tmp/internhub-cv-preview.pdf').write_bytes(pdf)
    assert ca.request(company_cv+'.pdf',raw=True)[0]==200
    long=copy.deepcopy(payload);long['revision']=latest['revision'];long['summary']='Detailed Unicode experience ČĆŽŠĐ. '*120
    for entry in long['experience']:entry['description']='Development and testing. '*100
    code,long_cv=a.mutate('/api/student/cv','PUT',long);assert code==200
    code,long_pdf=a.request('/api/student/cv.pdf',raw=True);assert code==200 and len(PdfReader(io.BytesIO(long_pdf)).pages)>1
    Path('/tmp/internhub-cv-long.pdf').write_bytes(long_pdf)
    print('PASS: owned CV sections, registry separation, revision conflicts, valid/invalid photos, private candidate access for all statuses and Unicode/photo/multipage PDFs.')

if __name__=='__main__':
    try: main()
    finally: cleanup()
