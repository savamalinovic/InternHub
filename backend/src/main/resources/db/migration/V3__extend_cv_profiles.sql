ALTER TABLE cv_profiles ADD COLUMN first_name VARCHAR(100), ADD COLUMN last_name VARCHAR(100), ADD COLUMN email VARCHAR(254);
UPDATE cv_profiles cv SET first_name=s.first_name,last_name=s.last_name,email=s.email FROM students s WHERE s.id=cv.student_id;
ALTER TABLE cv_profiles ALTER COLUMN first_name SET NOT NULL, ALTER COLUMN last_name SET NOT NULL, ALTER COLUMN email SET NOT NULL;
ALTER TABLE cv_education ADD COLUMN type VARCHAR(20) NOT NULL DEFAULT 'EDUCATION' CHECK (type IN ('EDUCATION','TRAINING'));
