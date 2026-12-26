-- Conserva el historial mientras valida que cada elemento de la cola pertenece a su sede.
BEGIN;
SET LOCAL lock_timeout = '5s';
SET LOCAL statement_timeout = '60s';
SET LOCAL search_path = public, pg_catalog;
-- Block concurrent queue/history mutations during repair and validation.
LOCK TABLE public.notification_queue, public.notification_history IN SHARE ROW EXCLUSIVE MODE;
    -- Keep delivery evidence and its tenant; detach only an invalid queue reference.
    -- Never copy the queue tenant onto history: that would move evidence across institutions.
    UPDATE public.notification_history h
       SET queue_id = NULL
     WHERE h.queue_id IS NOT NULL
       AND NOT EXISTS (
           SELECT 1 FROM public.notification_queue q
            WHERE q.id = h.queue_id
              AND (h.tenant_id IS NULL OR q.tenant_id = h.tenant_id)
       );
DO $history_queue$
BEGIN
    IF NOT EXISTS (SELECT 1 FROM pg_constraint
        WHERE conrelid = 'public.notification_history'::regclass AND conname = 'fk_history_queue_tenant') THEN
        ALTER TABLE public.notification_history ADD CONSTRAINT fk_history_queue_tenant
            FOREIGN KEY (queue_id, tenant_id) REFERENCES public.notification_queue(id, tenant_id)
            ON DELETE SET NULL (queue_id);
    END IF;
    ALTER TABLE public.notification_history VALIDATE CONSTRAINT fk_history_queue_tenant;
END;
$history_queue$;
COMMIT;
