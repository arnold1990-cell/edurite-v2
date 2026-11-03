ALTER TABLE tutor_sessions
    ADD COLUMN IF NOT EXISTS conversation_summary TEXT,
    ADD COLUMN IF NOT EXISTS summary_updated_at TIMESTAMPTZ;

ALTER TABLE tutor_messages
    ADD COLUMN IF NOT EXISTS generation_status VARCHAR(20) NOT NULL DEFAULT 'COMPLETED',
    ADD COLUMN IF NOT EXISTS error_code VARCHAR(80),
    ADD COLUMN IF NOT EXISTS client_message_id VARCHAR(120);

CREATE INDEX IF NOT EXISTS idx_tutor_messages_session_client_message
    ON tutor_messages(session_id, client_message_id)
    WHERE client_message_id IS NOT NULL;
