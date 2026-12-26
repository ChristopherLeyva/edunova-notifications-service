BEGIN;
SET LOCAL lock_timeout = '10s';
LOCK TABLE public.mobile_devices, public.mobile_sessions, public.notification_inbox IN SHARE ROW EXCLUSIVE MODE;
-- Keep existing business keys unique, including installations with legacy non-unique indexes.
DO $business_keys$
BEGIN
    IF EXISTS (SELECT 1 FROM public.mobile_devices GROUP BY device_id HAVING count(*) > 1) THEN
        RAISE EXCEPTION 'Duplicate installation identifiers require explicit reconciliation';
    END IF;
    IF EXISTS (SELECT 1 FROM public.mobile_sessions GROUP BY refresh_token HAVING count(*) > 1) THEN
        RAISE EXCEPTION 'Duplicate refresh tokens require explicit session reconciliation';
    END IF;
    IF EXISTS (SELECT 1 FROM pg_index WHERE indexrelid = to_regclass('public.idx_mobile_devices_device') AND NOT indisunique) THEN
        DROP INDEX public.idx_mobile_devices_device;
    END IF;
    IF EXISTS (SELECT 1 FROM pg_index WHERE indexrelid = to_regclass('public.uq_mobile_sessions_refresh') AND NOT indisunique) THEN
        DROP INDEX public.uq_mobile_sessions_refresh;
    END IF;
    CREATE UNIQUE INDEX IF NOT EXISTS idx_mobile_devices_device ON public.mobile_devices(device_id);
    CREATE UNIQUE INDEX IF NOT EXISTS uq_mobile_sessions_refresh ON public.mobile_sessions(refresh_token);
    IF NOT EXISTS (SELECT 1 FROM pg_constraint WHERE conrelid = 'public.notification_inbox'::regclass AND conname = 'ck_inbox_title_length') THEN
        ALTER TABLE public.notification_inbox ADD CONSTRAINT ck_inbox_title_length
            CHECK (char_length(title) <= 100) NOT VALID;
    END IF;
    ALTER TABLE public.notification_inbox VALIDATE CONSTRAINT ck_inbox_title_length;
END;
$business_keys$;
COMMIT;
