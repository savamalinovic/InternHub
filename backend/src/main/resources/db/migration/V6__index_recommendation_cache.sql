CREATE UNIQUE INDEX uq_recommendation_cache ON recommendation_runs(student_id, cv_revision, catalog_fingerprint, provider, model);
