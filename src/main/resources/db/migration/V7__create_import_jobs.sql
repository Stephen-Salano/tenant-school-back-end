-- V7__create_import_jobs.sql
CREATE TABLE import_jobs (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    tenant_id UUID NOT NULL REFERENCES schools(id) ON DELETE CASCADE,
    job_type VARCHAR(30) NOT NULL,
    status VARCHAR(30) NOT NULL DEFAULT 'QUEUED',
    total_rows INT NOT NULL DEFAULT 0,
    processed_rows INT NOT NULL DEFAULT 0,
    success_rows INT NOT NULL DEFAULT 0,
    error_rows INT NOT NULL DEFAULT 0,
    error_details JSONB NOT NULL DEFAULT '[]',
    raw_data JSONB,
    completed_at TIMESTAMP,
    -- Auditable columns
    created_by UUID,
    created_at TIMESTAMP NOT NULL DEFAULT now(),
    updated_by UUID,
    updated_at TIMESTAMP NOT NULL DEFAULT now()
);

CREATE INDEX idx_import_jobs_tenant_id ON import_jobs(tenant_id);
CREATE INDEX idx_import_jobs_status ON import_jobs(status);
CREATE INDEX idx_import_jobs_tenant_created ON import_jobs(tenant_id, created_at DESC);

-- GIN index on errorDetails for future queries like "all jobs with errors in field X"
CREATE INDEX idx_import_jobs_error_details_gin ON import_jobs USING gin(error_details);

COMMENT ON TABLE import_jobs IS 'Tracks bulk CSV import jobs per tenant.';
COMMENT ON COLUMN import_jobs.raw_data IS 'Parsed CSV rows as JSONB. Nulled out on job completion to reclaim space.';
COMMENT ON COLUMN import_jobs.error_details IS 'Array of {row, field, issue, rawValue} objects. Appended per batch.';
