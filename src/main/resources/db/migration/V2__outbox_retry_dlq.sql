-- Add retry backoff and Dead-Letter Queue (DLQ) support to the Transactional Outbox table

ALTER TABLE outbox_events
    ADD COLUMN IF NOT EXISTS retry_count INT NOT NULL DEFAULT 0;

ALTER TABLE outbox_events
    ADD COLUMN IF NOT EXISTS next_attempt_at TIMESTAMP WITH TIME ZONE;

ALTER TABLE outbox_events
    ADD COLUMN IF NOT EXISTS last_error TEXT;

CREATE INDEX IF NOT EXISTS idx_outbox_pending_next_attempt
    ON outbox_events(status, next_attempt_at, created_at);
