-- V19__create_tenant_channel_configs.sql
CREATE TABLE tenant_channel_configs (
    tenant_id UUID PRIMARY KEY REFERENCES schools(id) ON DELETE CASCADE,
    email_enabled BOOLEAN DEFAULT true NOT NULL,
    sms_enabled BOOLEAN DEFAULT false NOT NULL,
    email_from_name VARCHAR(100),
    email_reply_to VARCHAR(100),
    created_by UUID,
    created_at TIMESTAMP NOT NULL DEFAULT now(),
    updated_by UUID,
    updated_at TIMESTAMP NOT NULL DEFAULT now()
);

COMMENT ON TABLE tenant_channel_configs IS 'Per-tenant communication channel toggles. One row per school, created on provisioning.';
COMMENT ON COLUMN tenant_channel_configs.email_enabled IS 'Master toggle for all email sends from this school.';
COMMENT ON COLUMN tenant_channel_configs.sms_enabled IS 'Master toggle for all SMS sends from this school.';
COMMENT ON COLUMN tenant_channel_configs.email_from_name IS 'Overrides the default from-name in school-originated emails.';
COMMENT ON COLUMN tenant_channel_configs.email_reply_to IS 'Reply-to address for school-originated emails.';
