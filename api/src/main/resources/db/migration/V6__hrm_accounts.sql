-- Staff who sign in with their BF-HRM account. BF-HRM owns the name, role and active state of these rows.
ALTER TABLE users ALTER COLUMN email SET DATA TYPE VARCHAR(254);
ALTER TABLE users ADD COLUMN hrm_employee_id VARCHAR(36) UNIQUE;
-- Changes in BF-HRM when the password does. A new value ends the sessions here.
ALTER TABLE users ADD COLUMN hrm_session_version INTEGER NOT NULL DEFAULT 0;
