-- V17: Add version columns for optimistic locking
ALTER TABLE schools ADD COLUMN version BIGINT DEFAULT 0 NOT NULL;
ALTER TABLE school_profiles ADD COLUMN version BIGINT DEFAULT 0 NOT NULL;
