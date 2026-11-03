-- Additive migration: legacy messages and sessions remain untouched.
ALTER TABLE tutor_sessions ADD COLUMN IF NOT EXISTS summary_message_count INTEGER NOT NULL DEFAULT 0;
ALTER TABLE tutor_messages ALTER COLUMN client_message_id TYPE VARCHAR(128);
-- Older clients could reuse IDs. Keep every message but only the first replay key.
WITH duplicates AS (
    SELECT id, row_number() OVER (PARTITION BY session_id, client_message_id ORDER BY created_at, id) AS n
    FROM tutor_messages WHERE client_message_id IS NOT NULL
)
UPDATE tutor_messages SET client_message_id = NULL
WHERE id IN (SELECT id FROM duplicates WHERE n > 1);
CREATE UNIQUE INDEX IF NOT EXISTS uq_tutor_message_request
    ON tutor_messages(session_id, client_message_id) WHERE client_message_id IS NOT NULL;
