-- Bumping token_version invalidates every JWT already issued to that user.
ALTER TABLE users ADD COLUMN token_version INTEGER NOT NULL DEFAULT 0;
