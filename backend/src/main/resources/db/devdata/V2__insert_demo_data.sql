-- Local development fixtures; loaded only by the dev profile.
INSERT INTO user_accounts (username, password_hash, role, active) VALUES
 ('faculty.demo', '$2b$12$WqaNmgBlPCh1eBO8/x6DTeHVF1pcDIZau2PmoF1ARlhr9S6ks1cPm', 'FACULTY', TRUE),
 ('student.demo', '$2b$12$WqaNmgBlPCh1eBO8/x6DTeHVF1pcDIZau2PmoF1ARlhr9S6ks1cPm', 'STUDENT', TRUE),
 ('company.demo', '$2b$12$WqaNmgBlPCh1eBO8/x6DTeHVF1pcDIZau2PmoF1ARlhr9S6ks1cPm', 'COMPANY', TRUE),
 ('company.inactive', '$2b$12$WqaNmgBlPCh1eBO8/x6DTeHVF1pcDIZau2PmoF1ARlhr9S6ks1cPm', 'COMPANY', FALSE);
INSERT INTO students (account_id,index_number,first_name,last_name,email)
 SELECT id,'2025/001','Ana','Markovic','ana@example.test' FROM user_accounts WHERE username='student.demo';
INSERT INTO companies (account_id,name,description,email)
 SELECT id,'Northstar Software','Software engineering internships','careers@example.test' FROM user_accounts WHERE username='company.demo';
INSERT INTO companies (account_id,name,description,email)
 SELECT id,'River Labs','Inactive example company','river@example.test' FROM user_accounts WHERE username='company.inactive';
INSERT INTO cv_profiles (student_id,summary) SELECT id,'Software engineering student interested in Java, Angular and web development.' FROM students WHERE index_number='2025/001';
INSERT INTO skills (name) VALUES ('Java'),('SQL'),('TypeScript');
INSERT INTO cv_skills (cv_id,skill_id) SELECT c.id,s.id FROM cv_profiles c CROSS JOIN skills s;
INSERT INTO cv_interests (cv_id,description) SELECT id,'Web application development' FROM cv_profiles;
INSERT INTO cv_education (cv_id,institution,qualification,start_date) SELECT id,'Faculty of Electrical Engineering','Software Engineering',DATE '2023-10-01' FROM cv_profiles;
INSERT INTO technologies (name) VALUES ('Spring Boot'),('Angular'),('PostgreSQL');
INSERT INTO internships (company_id,title,description,requirements,start_date,end_date,status)
 SELECT id,'Java Backend Internship','Build REST services using Java and Spring Boot.','Basic Java and SQL',CURRENT_DATE + 14,CURRENT_DATE + 70,'PUBLISHED' FROM companies WHERE name='Northstar Software';
INSERT INTO internships (company_id,title,description,start_date,end_date,status)
 SELECT id,'Angular Frontend Internship','Build accessible interfaces using Angular and TypeScript.',CURRENT_DATE + 21,CURRENT_DATE + 77,'PUBLISHED' FROM companies WHERE name='Northstar Software';
INSERT INTO internships (company_id,title,description,start_date,end_date,status)
 SELECT id,'Data Engineering Internship','Explore data modelling with PostgreSQL.',CURRENT_DATE + 28,CURRENT_DATE + 84,'PUBLISHED' FROM companies WHERE name='Northstar Software';
INSERT INTO internship_technologies (internship_id,technology_id) SELECT i.id,t.id FROM internships i CROSS JOIN technologies t WHERE (i.title='Java Backend Internship' AND t.name IN ('Spring Boot','PostgreSQL')) OR (i.title='Angular Frontend Internship' AND t.name='Angular') OR (i.title='Data Engineering Internship' AND t.name='PostgreSQL');
INSERT INTO applications (student_id,internship_id,status,decided_at)
 SELECT s.id,i.id,CASE i.title WHEN 'Java Backend Internship' THEN 'ACCEPTED' WHEN 'Angular Frontend Internship' THEN 'PENDING' ELSE 'REJECTED' END,CASE WHEN i.title='Angular Frontend Internship' THEN NULL ELSE CURRENT_TIMESTAMP END FROM students s CROSS JOIN internships i;
