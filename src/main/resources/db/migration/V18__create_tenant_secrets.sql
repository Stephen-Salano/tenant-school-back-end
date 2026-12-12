-- V18__create_tenant_secrets.sql
CREATE TABLE tenant_secrets (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    tenant_id UUID NOT NULL REFERENCES schools(id) ON DELETE CASCADE,
    secret_type VARCHAR(50) NOT NULL,
    secret_value TEXT NOT NULL,
    description VARCHAR(255),
    is_active BOOLEAN DEFAULT true,
    created_by UUID,
    created_at TIMESTAMP NOT NULL DEFAULT now(),
    updated_by UUID,
    updated_at TIMESTAMP NOT NULL DEFAULT now()
);

CREATE UNIQUE INDEX idx_tenant_secrets_unique ON tenant_secrets(tenant_id, secret_type);
CREATE INDEX idx_tenant_secrets_tenant ON tenant_secrets(tenant_id);

COMMENT ON TABLE tenant_secrets IS 'Per-tenant provider credentials (Resend, AT, M-Pesa). One row per type per school.';
COMMENT ON COLUMN tenant_secrets.secret_value IS 'Plaintext credential value. Vault sidecar encryption added in SM7.';
COMMENT ON COLUMN tenant_secrets.is_active IS 'Soft disable a credential without deleting it.';
