-- Emergency rollback: stop all Notifications writers before running this script.
-- Recreates legacy columns from normalized rows; keeps the new tables intact.
-- Do not run on every startup. Deploy the old image only after this transaction succeeds.
BEGIN;
SET LOCAL lock_timeout = '10s';
SET LOCAL search_path = public, pg_catalog;
ALTER TABLE conversations ADD COLUMN IF NOT EXISTS participants UUID[];
ALTER TABLE conversations ADD COLUMN IF NOT EXISTS student_ids UUID[];
ALTER TABLE notification_inbox ADD COLUMN IF NOT EXISTS tags TEXT[];
UPDATE conversations c SET participants = ARRAY(
    SELECT p.participant_user_id FROM conversation_participants p
    WHERE p.conversation_id=c.id AND p.tenant_id=c.tenant_id ORDER BY p.position);
UPDATE conversations c SET student_ids = ARRAY(
    SELECT s.student_id FROM conversation_students s
    WHERE s.conversation_id=c.id AND s.tenant_id=c.tenant_id ORDER BY s.position);
UPDATE notification_inbox n SET tags = (
    SELECT array_agg(t.tag ORDER BY t.position) FROM notification_inbox_tags t
    WHERE t.notification_id=n.id AND t.tenant_id=n.tenant_id);
ALTER TABLE conversations ALTER COLUMN participants SET DEFAULT '{}'::uuid[], ALTER COLUMN participants SET NOT NULL;
CREATE INDEX IF NOT EXISTS idx_conversations_participants ON conversations USING GIN(participants);
COMMIT;
