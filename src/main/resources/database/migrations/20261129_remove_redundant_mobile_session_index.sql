BEGIN;
SET LOCAL lock_timeout = '5s';
SET LOCAL statement_timeout = '60s';
SET LOCAL search_path = public, pg_catalog;

CREATE INDEX IF NOT EXISTS idx_mobile_sessions_device_owner
    ON public.mobile_sessions(device_id, user_id);

DO $session_index$
BEGIN
    IF NOT EXISTS (
        SELECT 1
          FROM pg_index i
          JOIN pg_class c ON c.oid = i.indexrelid
          JOIN pg_am a ON a.oid = c.relam
         WHERE i.indexrelid = 'public.idx_mobile_sessions_device_owner'::regclass
           AND i.indrelid = 'public.mobile_sessions'::regclass
           AND a.amname = 'btree'
           AND i.indisvalid AND i.indisready AND NOT i.indisunique
           AND i.indpred IS NULL AND i.indexprs IS NULL
           AND i.indnkeyatts = 2 AND i.indnatts = 2
           AND pg_get_indexdef(i.indexrelid, 1, true) = 'device_id'
           AND pg_get_indexdef(i.indexrelid, 2, true) = 'user_id'
    ) THEN
        RAISE EXCEPTION 'The device owner index is not a valid replacement';
    END IF;
END;
$session_index$;

DROP INDEX IF EXISTS public.idx_mobile_sessions_device;
COMMIT;
