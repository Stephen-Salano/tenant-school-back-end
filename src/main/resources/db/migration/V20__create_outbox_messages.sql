-- V20__create_outbox_messages.sql
-- Transactional outbox: emails are written in the same transaction as the business
-- change and relayed to RabbitMQ only after commit. Rows are deleted once relayed.
CREATE TABLE outbox_messages (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    tenant_id UUID NOT NULL,
    exchange VARCHAR(255) NOT NULL,
    routing_key VARCHAR(255) NOT NULL,
    payload JSONB NOT NULL,
    attempts INT NOT NULL DEFAULT 0,
    last_error VARCHAR(1000),
    next_attempt_at TIMESTAMP NOT NULL DEFAULT now(),
    created_at TIMESTAMP NOT NULL DEFAULT now()
);

CREATE INDEX idx_outbox_messages_next_attempt ON outbox_messages(next_attempt_at, created_at);

COMMENT ON TABLE outbox_messages IS 'Pending broker messages, written transactionally and deleted after relay.';
COMMENT ON COLUMN outbox_messages.payload IS 'Serialized message. May hold a first-login password until relayed; never retained after.';
