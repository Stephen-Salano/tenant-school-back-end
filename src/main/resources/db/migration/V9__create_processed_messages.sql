-- V9__create_processed_messages.sql
CREATE TABLE processed_messages (
    idempotency_key VARCHAR(255) PRIMARY KEY,
    tenant_id UUID NOT NULL REFERENCES schools(id) ON DELETE CASCADE,
    message_type VARCHAR(50),
    -- Auditable columns
    created_by UUID,
    created_at TIMESTAMP NOT NULL DEFAULT now(),
    updated_by UUID,
    updated_at TIMESTAMP NOT NULL DEFAULT now()
);

CREATE INDEX idx_processed_messages_tenant ON processed_messages(tenant_id);

COMMENT ON TABLE processed_messages IS 'Tracks RabbitMQ messages already processed to prevent double execution.';
