-- V21__add_import_jobs_row_outcomes.sql
-- ImportJob.rowOutcomes (per-row SUCCESS/FAILED report) was mapped without a migration.
-- IF NOT EXISTS: databases whose schema was managed by Hibernate may already have it.
ALTER TABLE import_jobs ADD COLUMN IF NOT EXISTS row_outcomes JSONB;

COMMENT ON COLUMN import_jobs.row_outcomes IS 'Array of {row, status, finalIdentifier, message}. Appended per batch.';
