ALTER TABLE user_accounts ADD COLUMN credential_version BIGINT NOT NULL DEFAULT 0 CHECK (credential_version >= 0);
ALTER TABLE weekly_entries ADD COLUMN revision INTEGER NOT NULL DEFAULT 1 CHECK (revision > 0);
ALTER TABLE company_evaluations ADD COLUMN revision INTEGER NOT NULL DEFAULT 1 CHECK (revision > 0);
ALTER TABLE faculty_evaluations ADD COLUMN revision INTEGER NOT NULL DEFAULT 1 CHECK (revision > 0);
ALTER TABLE applications ADD COLUMN diary_revision INTEGER NOT NULL DEFAULT 0 CHECK (diary_revision >= 0);
UPDATE applications a SET diary_revision=COALESCE((SELECT MAX(e.revision) FROM weekly_entries e WHERE e.application_id=a.id),0);
