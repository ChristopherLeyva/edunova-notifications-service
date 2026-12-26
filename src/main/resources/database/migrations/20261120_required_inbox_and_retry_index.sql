BEGIN;
SET LOCAL lock_timeout = '5s';
UPDATE notification_inbox SET type = 'message' WHERE type IS NULL;
UPDATE notification_inbox SET priority = 'normal' WHERE priority IS NULL;
UPDATE notification_inbox SET is_acknowledged = FALSE WHERE is_acknowledged IS NULL;
ALTER TABLE notification_inbox ALTER COLUMN type SET NOT NULL, ALTER COLUMN priority SET NOT NULL, ALTER COLUMN is_acknowledged SET NOT NULL;
DROP INDEX IF EXISTS idx_queue_retry_due;
CREATE INDEX idx_queue_retry_due ON notification_queue(created_at) INCLUDE (next_retry_at)
WHERE status = 'PENDING' AND tenant_id IS NOT NULL AND retry_count < max_retries;
COMMIT;
