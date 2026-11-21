CREATE INDEX idx_applications_student_history ON applications(student_id, applied_at DESC, id DESC);
