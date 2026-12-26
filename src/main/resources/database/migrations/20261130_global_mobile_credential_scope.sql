BEGIN;
COMMENT ON TABLE public.mobile_devices IS 'Global account credentials: installation belongs to user_id, independent of institution selection. Institutional data remains tenant scoped.';
COMMENT ON TABLE public.mobile_sessions IS 'Global account credentials: session and refresh token belong to user_id; revocation applies across institution selections.';
COMMIT;
