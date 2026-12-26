-- Preserve existing records. Unsupported statuses abort the transaction for review.
BEGIN;
SET LOCAL lock_timeout = '10s';
SET LOCAL search_path = public, pg_catalog;
DO $broadcast_states$
BEGIN
    IF NOT EXISTS (SELECT 1 FROM pg_constraint WHERE conrelid='public.broadcast_messages'::regclass AND conname='ck_broadcast_status') THEN
        ALTER TABLE broadcast_messages ADD CONSTRAINT ck_broadcast_status
            CHECK (status IN ('PENDING','SENT','FAILED','REPLAYED')) NOT VALID;
    END IF;
    ALTER TABLE broadcast_messages VALIDATE CONSTRAINT ck_broadcast_status;
END;
$broadcast_states$;
COMMIT;
