-- Abort on unsupported historical states; never rewrite or remove delivery records.
BEGIN;
SET LOCAL lock_timeout = '5s';
SET LOCAL statement_timeout = '60s';
SET LOCAL search_path = public, pg_catalog;
DO $history_states$
BEGIN
    IF NOT EXISTS (SELECT 1 FROM pg_constraint WHERE conrelid='public.notification_history'::regclass AND conname='ck_history_status') THEN
        ALTER TABLE notification_history ADD CONSTRAINT ck_history_status
            CHECK (status IN ('PENDING','SENT','FAILED')) NOT VALID;
    END IF;
    ALTER TABLE notification_history VALIDATE CONSTRAINT ck_history_status;
END;
$history_states$;
CREATE INDEX IF NOT EXISTS idx_messages_conversation_tenant ON conversation_messages(conversation_id, tenant_id);
CREATE INDEX IF NOT EXISTS idx_history_queue_tenant ON notification_history(queue_id, tenant_id);
CREATE INDEX IF NOT EXISTS idx_inbox_conversation_tenant ON notification_inbox(conversation_id, tenant_id);
CREATE INDEX IF NOT EXISTS idx_responses_notification_tenant ON notification_responses(notification_id, tenant_id);
-- The composite replacements also support lookups by their leading column.
DROP INDEX IF EXISTS idx_history_queue;
DROP INDEX IF EXISTS idx_inbox_conversation;
DROP INDEX IF EXISTS idx_queue_retry_due;
CREATE INDEX idx_queue_retry_due ON notification_queue(status, created_at, next_retry_at)
    WHERE tenant_id IS NOT NULL;
ANALYZE public.conversations,
    public.conversation_messages,
    public.conversation_participants,
    public.conversation_students,
    public.notification_queue,
    public.notification_inbox,
    public.notification_inbox_tags,
    public.notification_history,
    public.notification_responses,
    public.broadcast_messages,
    public.notification_events,
    public.mobile_access_requests,
    public.mobile_devices,
    public.mobile_sessions,
    public.justification_requests;
COMMIT;
