-- Falla de forma atómica si no se puede determinar la sede de los datos históricos.
BEGIN;
SET LOCAL lock_timeout = '5s';
SET LOCAL statement_timeout = '60s';
-- Tenant-scoped records cannot bypass business uniqueness with a NULL tenant.
-- Existing unknown ownership must be reviewed, never assigned an invented tenant.
ALTER TABLE public.conversations ALTER COLUMN tenant_id SET NOT NULL;
ALTER TABLE public.conversation_messages ALTER COLUMN tenant_id SET NOT NULL;
ALTER TABLE public.notification_queue ALTER COLUMN tenant_id SET NOT NULL;
ALTER TABLE public.notification_inbox ALTER COLUMN tenant_id SET NOT NULL;
ALTER TABLE public.notification_history ALTER COLUMN tenant_id SET NOT NULL;
ALTER TABLE public.notification_responses ALTER COLUMN tenant_id SET NOT NULL;
ALTER TABLE public.broadcast_messages ALTER COLUMN tenant_id SET NOT NULL;
ALTER TABLE public.notification_events ALTER COLUMN tenant_id SET NOT NULL;
ALTER TABLE public.justification_requests ALTER COLUMN tenant_id SET NOT NULL;

-- Keep the cached count consistent for every writer, including soft deletes and moves.
CREATE OR REPLACE FUNCTION public.derive_conversation_message_count() RETURNS trigger
LANGUAGE plpgsql AS $count$
BEGIN
    NEW.message_count := (SELECT count(*) FROM public.conversation_messages
        WHERE conversation_id = NEW.id AND tenant_id = NEW.tenant_id AND deleted_at IS NULL);
    RETURN NEW;
END;
$count$;
DROP TRIGGER IF EXISTS derive_conversation_message_count ON public.conversations;
CREATE TRIGGER derive_conversation_message_count
    BEFORE INSERT OR UPDATE ON public.conversations FOR EACH ROW
    EXECUTE FUNCTION public.derive_conversation_message_count();

CREATE OR REPLACE FUNCTION public.refresh_conversation_message_count() RETURNS trigger
LANGUAGE plpgsql AS $refresh$
BEGIN
    -- Lock both parents in a stable order before refreshing a moved message.
    IF TG_OP = 'UPDATE' THEN
        PERFORM id FROM public.conversations
        WHERE (id = OLD.conversation_id AND tenant_id = OLD.tenant_id)
           OR (id = NEW.conversation_id AND tenant_id = NEW.tenant_id)
        ORDER BY id FOR UPDATE;
    END IF;
    IF TG_OP <> 'INSERT' THEN
        UPDATE public.conversations SET message_count = message_count
        WHERE id = OLD.conversation_id AND tenant_id = OLD.tenant_id;
    END IF;
    IF TG_OP <> 'DELETE' THEN
        UPDATE public.conversations SET message_count = message_count
        WHERE id = NEW.conversation_id AND tenant_id = NEW.tenant_id;
    END IF;
    RETURN NULL;
END;
$refresh$;
DROP TRIGGER IF EXISTS refresh_conversation_message_count ON public.conversation_messages;
CREATE TRIGGER refresh_conversation_message_count
    AFTER INSERT OR UPDATE OR DELETE ON public.conversation_messages FOR EACH ROW
    EXECUTE FUNCTION public.refresh_conversation_message_count();
-- Repair previous counters without changing messages or ownership.
UPDATE public.conversations SET message_count = message_count;
COMMIT;
