-- V8__create_messages_table.sql
CREATE TABLE messages (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    tenant_id UUID NOT NULL REFERENCES schools(id) ON DELETE CASCADE,
    type VARCHAR(30) NOT NULL,
    target_audience VARCHAR(30),
    title VARCHAR(255) NOT NULL,
    content TEXT NOT NULL,
    attachment_url TEXT,
    recipient_identifier VARCHAR(255),
    is_active BOOLEAN NOT NULL DEFAULT TRUE,
    -- Auditable columns
    created_by UUID,
    created_at TIMESTAMP NOT NULL DEFAULT now(),
    updated_by UUID,
    updated_at TIMESTAMP NOT NULL DEFAULT now()
);

CREATE INDEX idx_messages_tenant_type ON messages(tenant_id, type);
CREATE INDEX idx_messages_audience ON messages(target_audience);
CREATE INDEX idx_messages_tenant_created ON messages(tenant_id, created_at DESC);

COMMENT ON TABLE messages IS 'Stores notice board entries, school-wide announcements, and communication logs.';
