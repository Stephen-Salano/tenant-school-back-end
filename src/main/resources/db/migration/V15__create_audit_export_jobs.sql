CREATE TABLE audit_export_jobs (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    requesting_user_id UUID NOT NULL,
    tenant_id UUID REFERENCES schools(id) ON DELETE SET NULL,
    status VARCHAR(20) NOT NULL DEFAULT 'QUEUED',
    criteria JSONB NOT NULL,
    total_records INT,
    redis_key VARCHAR(255),
    failure_reason TEXT,
    completed_at TIMESTAMP,
    created_by UUID,
    created_at TIMESTAMP NOT NULL DEFAULT now(),
    updated_by UUID,
    updated_at TIMESTAMP NOT NULL DEFAULT now()
);

CREATE INDEX idx_audit_export_jobs_status ON audit_export_jobs(status);
CREATE INDEX idx_audit_export_jobs_requesting_user_id ON audit_export_jobs(requesting_user_id);
CREATE INDEX idx_audit_export_jobs_created_at ON audit_export_jobs(created_at);

COMMENT ON TABLE audit_export_jobs IS 'Tracks asynchronous audit export jobs for platform administrators.';
COMMENT ON COLUMN audit_export_jobs.criteria IS 'Persisted AuditExportRequest JSONB used by the background worker.';
COMMENT ON COLUMN audit_export_jobs.redis_key IS 'Internal Redis key for the exported CSV blob. Never exposed publicly.';
