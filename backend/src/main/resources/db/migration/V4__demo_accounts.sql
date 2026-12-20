-- Demo accounts: reached only through POST /api/auth/demo, reset on startup when DEMO_ENABLED is true
ALTER TABLE users ADD COLUMN demo boolean NOT NULL DEFAULT false;
