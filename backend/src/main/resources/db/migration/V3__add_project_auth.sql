-- Add optional Bearer auth guard settings to projects
ALTER TABLE projects ADD COLUMN auth_enabled BOOLEAN NOT NULL DEFAULT 0;
ALTER TABLE projects ADD COLUMN auth_token TEXT;
