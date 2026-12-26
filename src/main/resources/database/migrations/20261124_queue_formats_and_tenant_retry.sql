-- Validate existing values without changing or deleting delivery records.
BEGIN;
SET LOCAL search_path=public,pg_catalog;
SET LOCAL lock_timeout='5s';
SET LOCAL statement_timeout='60s';
DO $queue_values$
BEGIN
 IF NOT EXISTS(SELECT 1 FROM pg_constraint WHERE conrelid='notification_queue'::regclass AND conname='ck_queue_channel') THEN
  ALTER TABLE notification_queue ADD CONSTRAINT ck_queue_channel CHECK(channel IN ('web','externo','ambos')) NOT VALID;
 END IF;
 IF NOT EXISTS(SELECT 1 FROM pg_constraint WHERE conrelid='notification_queue'::regclass AND conname='ck_queue_priority') THEN
  ALTER TABLE notification_queue ADD CONSTRAINT ck_queue_priority CHECK(priority IN ('normal','urgente','alta','media','baja')) NOT VALID;
 END IF;
 ALTER TABLE notification_queue VALIDATE CONSTRAINT ck_queue_channel;
 ALTER TABLE notification_queue VALIDATE CONSTRAINT ck_queue_priority;
END;
$queue_values$;
CREATE INDEX IF NOT EXISTS idx_events_tenant_retry ON notification_events(tenant_id,next_retry_at,created_at) WHERE status='PENDING';
DROP INDEX IF EXISTS idx_queue_retry_due;
CREATE INDEX idx_queue_retry_due ON notification_queue(status,created_at,next_retry_at) WHERE tenant_id IS NOT NULL;
ANALYZE notification_queue;
ANALYZE notification_events;
COMMIT;
