-- Notifications: esquema oficial para PostgreSQL 16+ / Neon PostgreSQL 18.
-- Ejecutar COMPLETO en la base de Notifications. No contiene credenciales.
-- Inicialización atómica e idempotente: no elimina tablas ni datos históricos.
-- Spring ejecuta el archivo completo con ScriptUtils.EOF_STATEMENT_SEPARATOR.
-- User, Institution, Attendance y Academic son servicios externos: sus IDs no
-- tienen FK a tablas ajenas ni se crean copias de esos catálogos en esta base.

BEGIN;
SET LOCAL lock_timeout = '10s';
SET LOCAL search_path = public, pg_catalog;

-- 1. Conversaciones. gen_random_uuid() es nativo; no requiere uuid-ossp.
CREATE TABLE IF NOT EXISTS conversations (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    tenant_id UUID NOT NULL,
    title VARCHAR(255) NOT NULL CHECK (btrim(title) <> ''),
    type VARCHAR(20) NOT NULL DEFAULT 'direct' CHECK (type IN ('direct', 'group')),
    created_by UUID NOT NULL,
    last_message_at TIMESTAMPTZ,
    last_message_preview VARCHAR(255),
    message_count INTEGER NOT NULL DEFAULT 0 CHECK (message_count >= 0),
    is_active BOOLEAN NOT NULL DEFAULT TRUE,
    is_pinned BOOLEAN NOT NULL DEFAULT FALSE,
    deleted_at TIMESTAMPTZ,
    deleted_by UUID,
    created_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP
);

CREATE TABLE IF NOT EXISTS conversation_messages (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    conversation_id UUID NOT NULL,
    tenant_id UUID NOT NULL,
    sender_user_id UUID NOT NULL,
    sender_name VARCHAR(255),
    body TEXT NOT NULL CHECK (btrim(body) <> ''),
    source VARCHAR(20) NOT NULL DEFAULT 'unknown'
        CHECK (source IN ('web', 'mobile', 'system', 'unknown')),
    is_read BOOLEAN NOT NULL DEFAULT FALSE,
    read_at TIMESTAMPTZ,
    edited_at TIMESTAMPTZ,
    deleted_at TIMESTAMPTZ,
    deleted_by UUID,
    created_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP
);

-- Semántica de fechas: las columnas de instante son TIMESTAMPTZ y conservan el offset en
-- la base. La aplicación crea esos valores con LocalDateTime.now(ZoneId.of("America/Lima"));
-- esa interpretación se aplica uniformemente al escribir y al leer (no se conserva el
-- offset por separado en el modelo).
-- 2. Entrega: cola push, bandeja, historial y acuses.
CREATE TABLE IF NOT EXISTS notification_queue (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    tenant_id UUID NOT NULL,
    recipient_id UUID NOT NULL,
    channel VARCHAR(20) NOT NULL,
    notification_type VARCHAR(50) NOT NULL,
    rendered_title VARCHAR(500),
    rendered_body TEXT,
    priority VARCHAR(10) NOT NULL DEFAULT 'normal',
    status VARCHAR(20) NOT NULL DEFAULT 'PENDING',
    retry_count INTEGER NOT NULL DEFAULT 0 CHECK (retry_count >= 0),
    max_retries INTEGER NOT NULL DEFAULT 3 CHECK (max_retries >= 0),
    next_retry_at TIMESTAMPTZ,
    last_error TEXT,
    created_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP
);

CREATE TABLE IF NOT EXISTS notification_inbox (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    tenant_id UUID NOT NULL,
    recipient_user_id UUID NOT NULL,
    sender_user_id UUID,
    student_id UUID,
    conversation_id UUID,
    notification_type VARCHAR(50),
    title VARCHAR(255) NOT NULL,
    body TEXT NOT NULL,
    channel VARCHAR(20) NOT NULL DEFAULT 'web',
    category VARCHAR(100),
    sub_category VARCHAR(30),
    idempotency_key VARCHAR(255),
    is_read BOOLEAN NOT NULL DEFAULT FALSE,
    read_at TIMESTAMPTZ,
    metadata JSONB DEFAULT '{}'::jsonb,
    type VARCHAR(30) NOT NULL DEFAULT 'message',
    priority VARCHAR(10) NOT NULL DEFAULT 'normal',
    is_acknowledged BOOLEAN NOT NULL DEFAULT FALSE,
    acknowledged_at TIMESTAMPTZ,
    scheduled_at TIMESTAMPTZ,
    summary VARCHAR(255),
    created_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP
);

CREATE TABLE IF NOT EXISTS notification_history (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    tenant_id UUID NOT NULL,
    queue_id UUID,
    recipient_id UUID NOT NULL,
    sender_user_id UUID,
    channel VARCHAR(20) NOT NULL,
    notification_type VARCHAR(50),
    title VARCHAR(255) NOT NULL,
    body TEXT NOT NULL,
    status VARCHAR(20) NOT NULL DEFAULT 'SENT',
    channel_status VARCHAR(20),
    error_message TEXT,
    sent_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP
);

CREATE TABLE IF NOT EXISTS notification_responses (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    tenant_id UUID NOT NULL,
    notification_id UUID NOT NULL,
    responder_user_id UUID NOT NULL,
    response_type VARCHAR(20) NOT NULL DEFAULT 'acknowledged',
    response_text TEXT,
    created_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP
);

-- 3. Trazabilidad de avisos masivos y procesamiento de eventos entrantes.
CREATE TABLE IF NOT EXISTS broadcast_messages (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    tenant_id UUID NOT NULL,
    sender_user_id UUID NOT NULL,
    sender_role VARCHAR(20) NOT NULL,
    segment_type VARCHAR(20) NOT NULL,
    grade_id INTEGER,
    section_id INTEGER,
    notification_type VARCHAR(50) NOT NULL,
    recipient_count INTEGER NOT NULL DEFAULT 0 CHECK (recipient_count >= 0),
    status VARCHAR(20) NOT NULL DEFAULT 'SENT'
        CONSTRAINT ck_broadcast_status CHECK (status IN ('PENDING','SENT','FAILED','REPLAYED')),
    sent_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP
);

CREATE TABLE IF NOT EXISTS notification_events (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    tenant_id UUID NOT NULL,
    event_type VARCHAR(50) NOT NULL,
    source_service VARCHAR(30) NOT NULL,
    payload JSONB NOT NULL,
    status VARCHAR(20) NOT NULL DEFAULT 'PENDING',
    retry_count INTEGER NOT NULL DEFAULT 0 CHECK (retry_count >= 0),
    max_retries INTEGER NOT NULL DEFAULT 3 CHECK (max_retries >= 0),
    next_retry_at TIMESTAMPTZ,
    processed_at TIMESTAMPTZ,
    error_message TEXT,
    created_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP
);

-- 4. Acceso móvil: solicitudes, instalaciones y sesiones con refresh token.
CREATE TABLE IF NOT EXISTS mobile_access_requests (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    user_id UUID NOT NULL,
    dni VARCHAR(8) NOT NULL CHECK (dni ~ '^[0-9]{8}$'),
    phone_number VARCHAR(20) NOT NULL,
    first_name VARCHAR(100),
    last_name VARCHAR(100),
    status VARCHAR(12) NOT NULL DEFAULT 'PENDING'
        CHECK (status IN ('PENDING', 'APPROVED', 'REJECTED', 'EXPIRED')),
    device_id VARCHAR(255) NOT NULL,
    device_name VARCHAR(255),
    platform VARCHAR(20),
    created_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,
    expires_at TIMESTAMPTZ NOT NULL,
    decided_at TIMESTAMPTZ,
    decided_by UUID
);

CREATE TABLE IF NOT EXISTS mobile_devices (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    user_id UUID NOT NULL,
    device_name VARCHAR(255) NOT NULL,
    device_id VARCHAR(255) NOT NULL,
    platform VARCHAR(20) NOT NULL,
    push_token TEXT,
    ip_address VARCHAR(45),
    trusted BOOLEAN NOT NULL DEFAULT FALSE,
    first_seen_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,
    last_seen_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,
    created_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP
);

CREATE TABLE IF NOT EXISTS mobile_sessions (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    user_id UUID NOT NULL,
    device_id UUID NOT NULL,
    refresh_token VARCHAR(500) NOT NULL,
    ip_address VARCHAR(45),
    user_agent TEXT,
    is_active BOOLEAN NOT NULL DEFAULT TRUE,
    last_activity_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,
    expires_at TIMESTAMPTZ NOT NULL,
    created_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,
    closed_at TIMESTAMPTZ
);

-- 5. Justificaciones: el detalle de asistencia/alumno pertenece a otros servicios.
CREATE TABLE IF NOT EXISTS justification_requests (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    tenant_id UUID NOT NULL,
    attendance_id BIGINT NOT NULL CHECK (attendance_id > 0),
    student_id UUID NOT NULL,
    student_name VARCHAR(150),
    parent_id UUID NOT NULL,
    absence_date DATE NOT NULL,
    note VARCHAR(500) NOT NULL,
    photo_url VARCHAR(1000) NOT NULL,
    status VARCHAR(20) NOT NULL DEFAULT 'PENDIENTE'
        CHECK (status IN ('PENDIENTE', 'APROBADA', 'RECHAZADA')),
    rejection_reason VARCHAR(500),
    approved_by UUID,
    approved_at TIMESTAMPTZ,
    created_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP
);

-- Preserve rows, constraints and indexes when initializing an existing database.
DO $column_names$
DECLARE
    column_mapping RECORD;
BEGIN
    FOR column_mapping IN
        SELECT * FROM (VALUES
            ('notification_queue', 'destinatario_id', 'recipient_id'),
            ('notification_queue', 'canal', 'channel'),
            ('notification_queue', 'tipo', 'notification_type'),
            ('notification_queue', 'prioridad', 'priority'),
            ('notification_inbox', 'tipo', 'notification_type'),
            ('notification_history', 'destinatario_id', 'recipient_id'),
            ('notification_history', 'canal', 'channel'),
            ('notification_history', 'tipo', 'notification_type'),
            ('broadcast_messages', 'tipo', 'notification_type'),
            ('justification_requests', 'student_nombre', 'student_name'),
            ('justification_requests', 'fecha_falta', 'absence_date'),
            ('justification_requests', 'nota', 'note'),
            ('justification_requests', 'foto_url', 'photo_url'),
            ('justification_requests', 'estado', 'status'),
            ('justification_requests', 'motivo_rechazo', 'rejection_reason'),
            ('justification_requests', 'aprobado_por', 'approved_by'),
            ('justification_requests', 'aprobado_en', 'approved_at')
        ) AS names(table_name, previous_name, current_name)
    LOOP
        IF EXISTS (
            SELECT 1 FROM information_schema.columns
            WHERE table_schema = 'public'
              AND table_name = column_mapping.table_name
              AND column_name = column_mapping.previous_name
        ) THEN
            EXECUTE format('ALTER TABLE public.%I RENAME COLUMN %I TO %I',
                column_mapping.table_name, column_mapping.previous_name, column_mapping.current_name);
        END IF;
    END LOOP;
END;
$column_names$;

-- 6. Evolución aditiva y auditoría.
ALTER TABLE conversations ADD COLUMN IF NOT EXISTS deleted_at TIMESTAMPTZ;
-- Institución del apoderado: permite que el director apruebe solo solicitudes de su sede.
ALTER TABLE mobile_access_requests ADD COLUMN IF NOT EXISTS institution_id UUID;
ALTER TABLE conversations ADD COLUMN IF NOT EXISTS deleted_by UUID;
ALTER TABLE conversation_messages ADD COLUMN IF NOT EXISTS source VARCHAR(20) NOT NULL DEFAULT 'unknown';
ALTER TABLE conversation_messages ADD COLUMN IF NOT EXISTS edited_at TIMESTAMPTZ;
ALTER TABLE conversation_messages ADD COLUMN IF NOT EXISTS deleted_at TIMESTAMPTZ;
ALTER TABLE conversation_messages ADD COLUMN IF NOT EXISTS deleted_by UUID;
ALTER TABLE notification_queue ADD COLUMN IF NOT EXISTS next_retry_at TIMESTAMPTZ;
ALTER TABLE notification_queue ADD COLUMN IF NOT EXISTS notification_type VARCHAR(50);
ALTER TABLE notification_queue ADD COLUMN IF NOT EXISTS tenant_id UUID;
ALTER TABLE notification_inbox ADD COLUMN IF NOT EXISTS notification_type VARCHAR(50);
ALTER TABLE notification_inbox ADD COLUMN IF NOT EXISTS conversation_id UUID;
ALTER TABLE notification_history ADD COLUMN IF NOT EXISTS notification_type VARCHAR(50);
ALTER TABLE broadcast_messages ADD COLUMN IF NOT EXISTS notification_type VARCHAR(50);

DO $audit$
DECLARE
    table_name TEXT;
BEGIN
    FOREACH table_name IN ARRAY ARRAY[
        'conversations', 'conversation_messages', 'notification_queue',
        'notification_inbox', 'notification_history', 'notification_responses',
        'broadcast_messages', 'notification_events', 'mobile_access_requests',
        'mobile_devices', 'mobile_sessions', 'justification_requests'
    ] LOOP
        EXECUTE format('ALTER TABLE public.%I
            ADD COLUMN IF NOT EXISTS created_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,
            ADD COLUMN IF NOT EXISTS updated_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,
            ADD COLUMN IF NOT EXISTS created_by VARCHAR(100),
            ADD COLUMN IF NOT EXISTS updated_by VARCHAR(100),
            ADD COLUMN IF NOT EXISTS record_status CHAR(1) NOT NULL DEFAULT ''A''', table_name);
        -- conversations.created_by sigue siendo UUID: IF NOT EXISTS no lo cambia.
        EXECUTE format('ALTER TABLE public.%I
            ALTER COLUMN updated_at SET DEFAULT CURRENT_TIMESTAMP', table_name);
        IF NOT EXISTS (
            SELECT 1 FROM pg_constraint
            WHERE conrelid = format('public.%I', table_name)::regclass
              AND conname = 'ck_' || table_name || '_record_status'
        ) THEN
            EXECUTE format('ALTER TABLE public.%I ADD CONSTRAINT %I
                CHECK (record_status IN (''A'', ''I'', ''S'', ''P''))',
                table_name, 'ck_' || table_name || '_record_status');
        END IF;
    END LOOP;
END;
$audit$;

-- 7. Relaciones internas y claves de soporte. Los tenant NULL se conservan para
-- compatibilidad histórica; los casos de uso autorizan el tenant de cada acceso.
CREATE UNIQUE INDEX IF NOT EXISTS uq_conversations_id_tenant ON conversations(id, tenant_id);
CREATE UNIQUE INDEX IF NOT EXISTS uq_queue_id_tenant ON notification_queue(id, tenant_id);
CREATE UNIQUE INDEX IF NOT EXISTS uq_inbox_id_tenant ON notification_inbox(id, tenant_id);
CREATE UNIQUE INDEX IF NOT EXISTS uq_mobile_devices_id_user ON mobile_devices(id, user_id);
-- Conversaciones directas: par de participantes único por institución, en orden
-- canónico (menor, mayor user id): una conversación directa por sede entre dos usuarios.
ALTER TABLE conversations
    ADD COLUMN IF NOT EXISTS direct_min_user_id UUID,
    ADD COLUMN IF NOT EXISTS direct_max_user_id UUID;
CREATE UNIQUE INDEX IF NOT EXISTS uq_direct_conversation_pair
    ON conversations (tenant_id, direct_min_user_id, direct_max_user_id)
    WHERE type = 'direct' AND direct_min_user_id IS NOT NULL AND direct_max_user_id IS NOT NULL;

DO $relations$
BEGIN
    IF NOT EXISTS (SELECT 1 FROM pg_constraint WHERE conrelid = 'public.conversation_messages'::regclass AND conname = 'fk_messages_conversation') THEN
        ALTER TABLE conversation_messages ADD CONSTRAINT fk_messages_conversation
            FOREIGN KEY (conversation_id) REFERENCES conversations(id) ON DELETE CASCADE;
    END IF;
    IF NOT EXISTS (SELECT 1 FROM pg_constraint WHERE conrelid = 'public.conversation_messages'::regclass AND conname = 'fk_messages_conversation_tenant') THEN
        ALTER TABLE conversation_messages ADD CONSTRAINT fk_messages_conversation_tenant
            FOREIGN KEY (conversation_id, tenant_id) REFERENCES conversations(id, tenant_id) ON DELETE CASCADE;
    END IF;
    IF NOT EXISTS (SELECT 1 FROM pg_constraint WHERE conrelid = 'public.notification_inbox'::regclass AND conname = 'fk_inbox_conversation') THEN
        ALTER TABLE notification_inbox ADD CONSTRAINT fk_inbox_conversation
            FOREIGN KEY (conversation_id) REFERENCES conversations(id) ON DELETE SET NULL;
    END IF;
    IF NOT EXISTS (SELECT 1 FROM pg_constraint WHERE conrelid = 'public.notification_inbox'::regclass AND conname = 'fk_inbox_conversation_tenant') THEN
        ALTER TABLE notification_inbox ADD CONSTRAINT fk_inbox_conversation_tenant
            FOREIGN KEY (conversation_id, tenant_id) REFERENCES conversations(id, tenant_id)
            ON DELETE SET NULL (conversation_id);
    END IF;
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
    IF NOT EXISTS (SELECT 1 FROM pg_constraint WHERE conrelid = 'public.notification_history'::regclass AND conname = 'fk_history_queue') THEN
        ALTER TABLE notification_history ADD CONSTRAINT fk_history_queue
            FOREIGN KEY (queue_id) REFERENCES notification_queue(id) ON DELETE SET NULL;
    END IF;
    IF NOT EXISTS (SELECT 1 FROM pg_constraint WHERE conrelid = 'public.notification_history'::regclass AND conname = 'fk_history_queue_tenant') THEN
        ALTER TABLE notification_history ADD CONSTRAINT fk_history_queue_tenant
            FOREIGN KEY (queue_id, tenant_id) REFERENCES notification_queue(id, tenant_id)
            ON DELETE SET NULL (queue_id);
    END IF;
    ALTER TABLE public.notification_history VALIDATE CONSTRAINT fk_history_queue_tenant;
    IF NOT EXISTS (SELECT 1 FROM pg_constraint WHERE conrelid = 'public.notification_responses'::regclass AND conname = 'fk_responses_notification') THEN
        ALTER TABLE notification_responses ADD CONSTRAINT fk_responses_notification
            FOREIGN KEY (notification_id) REFERENCES notification_inbox(id) ON DELETE CASCADE;
    END IF;
    IF NOT EXISTS (SELECT 1 FROM pg_constraint WHERE conrelid = 'public.notification_responses'::regclass AND conname = 'fk_responses_notification_tenant') THEN
        ALTER TABLE notification_responses ADD CONSTRAINT fk_responses_notification_tenant
            FOREIGN KEY (notification_id, tenant_id) REFERENCES notification_inbox(id, tenant_id) ON DELETE CASCADE;
    END IF;
    IF NOT EXISTS (SELECT 1 FROM pg_constraint WHERE conrelid = 'public.mobile_sessions'::regclass AND conname = 'fk_sessions_device_owner') THEN
        ALTER TABLE mobile_sessions ADD CONSTRAINT fk_sessions_device_owner
            FOREIGN KEY (device_id, user_id) REFERENCES mobile_devices(id, user_id) ON DELETE CASCADE;
    END IF;
END;
$relations$;

-- Normalize repeated values without retaining array storage. Run only with the
-- compatible Notifications version (old writers must be stopped first).
CREATE UNIQUE INDEX IF NOT EXISTS uq_conversations_id_tenant ON conversations(id, tenant_id);
CREATE UNIQUE INDEX IF NOT EXISTS uq_inbox_id_tenant ON notification_inbox(id, tenant_id);

CREATE TABLE IF NOT EXISTS conversation_participants (
    conversation_id UUID NOT NULL,
    tenant_id UUID NOT NULL,
    participant_user_id UUID NOT NULL,
    position INTEGER NOT NULL CHECK (position >= 0),
    created_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,
    created_by VARCHAR(100), updated_by VARCHAR(100),
    record_status CHAR(1) NOT NULL DEFAULT 'A' CHECK (record_status IN ('A','I','S','P')),
    PRIMARY KEY (conversation_id, participant_user_id),
    UNIQUE (conversation_id, position),
    FOREIGN KEY (conversation_id, tenant_id) REFERENCES conversations(id, tenant_id) ON DELETE CASCADE
);
CREATE TABLE IF NOT EXISTS conversation_students (
    conversation_id UUID NOT NULL,
    tenant_id UUID NOT NULL,
    student_id UUID NOT NULL,
    position INTEGER NOT NULL CHECK (position >= 0),
    created_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,
    created_by VARCHAR(100), updated_by VARCHAR(100),
    record_status CHAR(1) NOT NULL DEFAULT 'A' CHECK (record_status IN ('A','I','S','P')),
    PRIMARY KEY (conversation_id, student_id),
    UNIQUE (conversation_id, position),
    FOREIGN KEY (conversation_id, tenant_id) REFERENCES conversations(id, tenant_id) ON DELETE CASCADE
);
-- Cascade-delete lookup pair: the index prefix includes the (conversation_id, tenant_id) FK.
CREATE INDEX IF NOT EXISTS idx_conversation_students_fk
    ON conversation_students(conversation_id, tenant_id, student_id);
CREATE TABLE IF NOT EXISTS notification_inbox_tags (
    notification_id UUID NOT NULL,
    tenant_id UUID NOT NULL,
    position INTEGER NOT NULL CHECK (position >= 0),
    tag TEXT,
    created_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,
    created_by VARCHAR(100), updated_by VARCHAR(100),
    record_status CHAR(1) NOT NULL DEFAULT 'A' CHECK (record_status IN ('A','I','S','P')),
    PRIMARY KEY (notification_id, position),
    FOREIGN KEY (notification_id, tenant_id) REFERENCES notification_inbox(id, tenant_id) ON DELETE CASCADE
);
-- Cascade-delete lookup pair: the index prefix includes the (notification_id, tenant_id) FK.
CREATE INDEX IF NOT EXISTS idx_notification_inbox_tags_fk
    ON notification_inbox_tags(notification_id, tenant_id, position);
CREATE INDEX IF NOT EXISTS idx_participants_tenant_user
    ON conversation_participants(tenant_id, participant_user_id, conversation_id);

DO $normalize_collections$
DECLARE
    invalid_rows BOOLEAN;
BEGIN
    IF EXISTS (SELECT 1 FROM information_schema.columns WHERE table_schema='public' AND table_name='conversations' AND column_name='participants') THEN
        EXECUTE 'SELECT EXISTS (SELECT 1 FROM conversations WHERE cardinality(participants)>0 AND (tenant_id IS NULL OR array_position(participants,NULL::uuid) IS NOT NULL))' INTO invalid_rows;
        IF invalid_rows THEN
            RAISE EXCEPTION 'Assign a verified tenant and review null participants before normalizing conversations';
        END IF;
        EXECUTE $copy$
            INSERT INTO conversation_participants(conversation_id, tenant_id, participant_user_id, position)
            SELECT c.id, c.tenant_id, member.user_id, (min(member.ordinal)-1)::integer
            FROM conversations c CROSS JOIN LATERAL unnest(c.participants) WITH ORDINALITY member(user_id,ordinal)
            GROUP BY c.id, c.tenant_id, member.user_id
            ON CONFLICT (conversation_id, participant_user_id) DO NOTHING
        $copy$;
        EXECUTE $check$
            SELECT EXISTS (SELECT 1 FROM conversations c CROSS JOIN LATERAL unnest(c.participants) member(user_id)
                WHERE NOT EXISTS (SELECT 1 FROM conversation_participants p
                    WHERE p.conversation_id=c.id AND p.tenant_id=c.tenant_id AND p.participant_user_id=member.user_id))
        $check$ INTO invalid_rows;
        IF invalid_rows THEN RAISE EXCEPTION 'Participant backfill verification failed'; END IF;
        ALTER TABLE conversations DROP COLUMN participants;
    END IF;
    IF EXISTS (SELECT 1 FROM information_schema.columns WHERE table_schema='public' AND table_name='conversations' AND column_name='student_ids') THEN
        EXECUTE 'SELECT EXISTS (SELECT 1 FROM conversations WHERE cardinality(student_ids)>0 AND (tenant_id IS NULL OR array_position(student_ids,NULL::uuid) IS NOT NULL))' INTO invalid_rows;
        IF invalid_rows THEN
            RAISE EXCEPTION 'Assign a verified tenant and review null student links before normalizing conversations';
        END IF;
        EXECUTE $copy$
            INSERT INTO conversation_students(conversation_id, tenant_id, student_id, position)
            SELECT c.id, c.tenant_id, member.student_id, (min(member.ordinal)-1)::integer
            FROM conversations c CROSS JOIN LATERAL unnest(c.student_ids) WITH ORDINALITY member(student_id,ordinal)
            GROUP BY c.id, c.tenant_id, member.student_id
            ON CONFLICT (conversation_id, student_id) DO NOTHING
        $copy$;
        EXECUTE $check$
            SELECT EXISTS (SELECT 1 FROM conversations c CROSS JOIN LATERAL unnest(c.student_ids) member(student_id)
                WHERE NOT EXISTS (SELECT 1 FROM conversation_students p
                    WHERE p.conversation_id=c.id AND p.tenant_id=c.tenant_id AND p.student_id=member.student_id))
        $check$ INTO invalid_rows;
        IF invalid_rows THEN RAISE EXCEPTION 'Student backfill verification failed'; END IF;
        ALTER TABLE conversations DROP COLUMN student_ids;
    END IF;
    IF EXISTS (SELECT 1 FROM information_schema.columns WHERE table_schema='public' AND table_name='notification_inbox' AND column_name='tags') THEN
        EXECUTE 'SELECT EXISTS (SELECT 1 FROM notification_inbox WHERE cardinality(tags)>0 AND tenant_id IS NULL)' INTO invalid_rows;
        IF invalid_rows THEN RAISE EXCEPTION 'Assign a verified tenant before normalizing inbox tags'; END IF;
        EXECUTE $copy$
            INSERT INTO notification_inbox_tags(notification_id, tenant_id, position, tag)
            SELECT n.id, n.tenant_id, (member.ordinal-1)::integer, member.tag
            FROM notification_inbox n CROSS JOIN LATERAL unnest(n.tags) WITH ORDINALITY member(tag,ordinal)
            ON CONFLICT (notification_id, position) DO NOTHING
        $copy$;
        EXECUTE $check$
            SELECT EXISTS (SELECT 1 FROM notification_inbox n CROSS JOIN LATERAL unnest(n.tags) WITH ORDINALITY member(tag,ordinal)
                WHERE NOT EXISTS (SELECT 1 FROM notification_inbox_tags t WHERE t.notification_id=n.id
                    AND t.tenant_id=n.tenant_id AND t.position=member.ordinal-1 AND t.tag IS NOT DISTINCT FROM member.tag))
        $check$ INTO invalid_rows;
        IF invalid_rows THEN RAISE EXCEPTION 'Inbox tag backfill verification failed'; END IF;
        ALTER TABLE notification_inbox DROP COLUMN tags;
    END IF;
END;
$normalize_collections$;

DO $allowed_states$
BEGIN
    IF NOT EXISTS (SELECT 1 FROM pg_constraint WHERE conrelid='public.notification_queue'::regclass AND conname='ck_queue_status') THEN
        ALTER TABLE notification_queue ADD CONSTRAINT ck_queue_status CHECK (status IN ('PENDING','SENT','FAILED'));
    END IF;
    IF NOT EXISTS (SELECT 1 FROM pg_constraint WHERE conrelid='public.notification_events'::regclass AND conname='ck_events_status') THEN
        ALTER TABLE notification_events ADD CONSTRAINT ck_events_status CHECK (status IN ('PENDING','PROCESSED','FAILED'));
    END IF;
    IF NOT EXISTS (SELECT 1 FROM pg_constraint WHERE conrelid='public.broadcast_messages'::regclass AND conname='ck_broadcast_status') THEN
        ALTER TABLE broadcast_messages ADD CONSTRAINT ck_broadcast_status
            CHECK (status IN ('PENDING','SENT','FAILED','REPLAYED')) NOT VALID;
    END IF;
    ALTER TABLE broadcast_messages VALIDATE CONSTRAINT ck_broadcast_status;
    IF NOT EXISTS (SELECT 1 FROM pg_constraint WHERE conrelid='public.notification_history'::regclass AND conname='ck_history_status') THEN
        ALTER TABLE notification_history ADD CONSTRAINT ck_history_status
            CHECK (status IN ('PENDING','SENT','FAILED')) NOT VALID;
    END IF;
    ALTER TABLE notification_history VALIDATE CONSTRAINT ck_history_status;
END;
$allowed_states$;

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

-- 8. Índices de las consultas reales y del ciclo de vida de los chats.
CREATE INDEX IF NOT EXISTS idx_conversations_created ON conversations(created_by);
CREATE INDEX IF NOT EXISTS idx_conversations_tenant ON conversations(tenant_id);
CREATE INDEX IF NOT EXISTS idx_conversations_tenant_active
    ON conversations(tenant_id, last_message_at DESC, created_at DESC) WHERE is_active = TRUE;
CREATE INDEX IF NOT EXISTS idx_conversations_deleted
    ON conversations(tenant_id, deleted_at DESC) WHERE deleted_at IS NOT NULL;
CREATE INDEX IF NOT EXISTS idx_conv_messages_conv ON conversation_messages(conversation_id, created_at, id);
CREATE INDEX IF NOT EXISTS idx_messages_conversation_tenant ON conversation_messages(conversation_id, tenant_id);
CREATE INDEX IF NOT EXISTS idx_conv_messages_sender ON conversation_messages(sender_user_id);
CREATE INDEX IF NOT EXISTS idx_conv_messages_tenant ON conversation_messages(tenant_id);
CREATE INDEX IF NOT EXISTS idx_conv_messages_unread
    ON conversation_messages(conversation_id, sender_user_id) WHERE is_read = FALSE AND deleted_at IS NULL;
CREATE INDEX IF NOT EXISTS idx_conv_messages_deleted
    ON conversation_messages(tenant_id, conversation_id, deleted_at) WHERE deleted_at IS NOT NULL;

CREATE INDEX IF NOT EXISTS idx_queue_status ON notification_queue(status);
CREATE INDEX IF NOT EXISTS idx_queue_tenant ON notification_queue(tenant_id);
DROP INDEX IF EXISTS idx_queue_retry_due;
-- Covers the status filter, the created_at ASC ordering and both branches of
-- (next_retry_at IS NULL OR next_retry_at <= NOW()).
CREATE INDEX idx_queue_retry_due
    ON notification_queue(status, created_at, next_retry_at)
    WHERE tenant_id IS NOT NULL;
-- Validaciones de dominio de channel y priority (notification_queue); se
-- re-declaran para bases ya existentes.
ALTER TABLE notification_queue
    DROP CONSTRAINT IF EXISTS chk_notification_queue_channel,
    DROP CONSTRAINT IF EXISTS chk_notification_queue_priority;
ALTER TABLE notification_queue
    ADD CONSTRAINT chk_notification_queue_channel CHECK (lower(channel) IN ('web', 'externo', 'ambos')),
    ADD CONSTRAINT chk_notification_queue_priority CHECK (lower(priority) IN ('normal', 'urgente', 'alta', 'media', 'baja'));
CREATE INDEX IF NOT EXISTS idx_inbox_tenant_recipient
    ON notification_inbox(tenant_id, recipient_user_id, created_at DESC);
CREATE INDEX IF NOT EXISTS idx_inbox_recipient_created ON notification_inbox(recipient_user_id, created_at DESC);
CREATE INDEX IF NOT EXISTS idx_inbox_tenant_unread
    ON notification_inbox(tenant_id, recipient_user_id) WHERE is_read = FALSE;
DROP INDEX IF EXISTS idx_inbox_conversation;
CREATE INDEX IF NOT EXISTS idx_inbox_conversation_tenant ON notification_inbox(conversation_id, tenant_id);
CREATE INDEX IF NOT EXISTS idx_history_tenant_recipient
    ON notification_history(tenant_id, recipient_id, sent_at DESC);
CREATE INDEX IF NOT EXISTS idx_history_recipient_sent ON notification_history(recipient_id, sent_at DESC);
CREATE INDEX IF NOT EXISTS idx_history_tenant_sent ON notification_history(tenant_id, sent_at DESC);
DROP INDEX IF EXISTS idx_history_queue;
CREATE INDEX IF NOT EXISTS idx_history_queue_tenant ON notification_history(queue_id, tenant_id);
-- A queued delivery produces a single history row. Keep historical duplicates
-- intact and enforce the key for canonical rows and all future inserts.
ALTER TABLE notification_history ADD COLUMN IF NOT EXISTS is_canonical BOOLEAN NOT NULL DEFAULT TRUE;
WITH ranked AS (
    SELECT id, ROW_NUMBER() OVER (PARTITION BY tenant_id, queue_id ORDER BY sent_at, id) AS ordinal
    FROM notification_history
    WHERE tenant_id IS NOT NULL AND queue_id IS NOT NULL AND is_canonical
)
UPDATE notification_history history SET is_canonical = FALSE
FROM ranked WHERE history.id = ranked.id AND ranked.ordinal > 1;
CREATE UNIQUE INDEX IF NOT EXISTS uq_history_tenant_queue
    ON notification_history(tenant_id, queue_id)
    WHERE tenant_id IS NOT NULL AND queue_id IS NOT NULL AND is_canonical;
CREATE INDEX IF NOT EXISTS idx_notif_responses_notif ON notification_responses(notification_id, created_at);
CREATE INDEX IF NOT EXISTS idx_responses_notification_tenant ON notification_responses(notification_id, tenant_id);
CREATE INDEX IF NOT EXISTS idx_responses_tenant ON notification_responses(tenant_id, notification_id);
ALTER TABLE broadcast_messages ADD COLUMN IF NOT EXISTS idempotency_key VARCHAR(100);
CREATE UNIQUE INDEX IF NOT EXISTS uq_broadcast_tenant_sender_key
    ON broadcast_messages(tenant_id, sender_user_id, idempotency_key)
    WHERE idempotency_key IS NOT NULL;
CREATE INDEX IF NOT EXISTS idx_broadcast_tenant ON broadcast_messages(tenant_id, sent_at DESC);
CREATE INDEX IF NOT EXISTS idx_broadcast_sender ON broadcast_messages(sender_user_id, sent_at DESC);
CREATE INDEX IF NOT EXISTS idx_events_tenant ON notification_events(tenant_id, created_at DESC);
CREATE INDEX IF NOT EXISTS idx_events_retry
    ON notification_events(next_retry_at, created_at) WHERE status = 'PENDING';
-- La consulta de reintentos por sede filtra tenant + status + vencimiento y
-- ordena por created_at: índice compuesto que atiende ese patrón.
CREATE INDEX IF NOT EXISTS idx_events_tenant_status_retry
    ON notification_events(tenant_id, status, next_retry_at, created_at);

CREATE INDEX IF NOT EXISTS idx_mobile_access_requests_status ON mobile_access_requests(status, created_at DESC);
CREATE INDEX IF NOT EXISTS idx_mobile_access_requests_user ON mobile_access_requests(user_id);
CREATE INDEX IF NOT EXISTS idx_mobile_access_requests_institution_status
    ON mobile_access_requests(institution_id, status, created_at DESC);
-- Excepciones explícitas entre sedes: son identidades de instalación y credenciales,
-- no claves de negocio de una institución. Por diseño, estas tres restricciones no
-- usan una sede enviada por un cliente sin autenticar.
-- mobile_devices.device_id identifies one Educom installation globally; registration
-- verifies its user owner and cannot create a second ownership record in another school.
-- mobile_access_requests.device_id has only ONE PENDING request per installation,
-- globally, even before a verified institution can be resolved. A terminal request
-- does not reserve the key permanently. The request UUID + user + installation proof,
-- institutional approval and atomic single-use consumption authorize session creation;
-- knowing/reusing the installation ID never grants access to a pending request.
-- Adding a client-selected tenant to this pending key would allow parallel requests
-- for the same installation rather than establish independently verified ownership.
-- refresh_token is a cryptographically random bearer credential, globally unique so
-- token lookup cannot authenticate a session in a different institution.
CREATE UNIQUE INDEX IF NOT EXISTS uq_mobile_access_requests_pending_device
    ON mobile_access_requests(device_id) WHERE status = 'PENDING';
CREATE INDEX IF NOT EXISTS idx_mobile_devices_user ON mobile_devices(user_id);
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

CREATE UNIQUE INDEX IF NOT EXISTS idx_mobile_devices_device ON mobile_devices(device_id);
CREATE UNIQUE INDEX IF NOT EXISTS uq_mobile_sessions_refresh ON mobile_sessions(refresh_token);
CREATE INDEX IF NOT EXISTS idx_mobile_sessions_active
    ON mobile_sessions(user_id, last_activity_at DESC) WHERE is_active = TRUE;
-- Cascade-delete lookup pair: the index prefix includes the (device_id, user_id) FK.
CREATE INDEX IF NOT EXISTS idx_mobile_sessions_device_owner ON mobile_sessions(device_id, user_id);
DROP INDEX IF EXISTS idx_mobile_sessions_device;
CREATE INDEX IF NOT EXISTS idx_mobile_sessions_expiry ON mobile_sessions(expires_at) WHERE is_active = TRUE;
CREATE INDEX IF NOT EXISTS idx_justif_parent ON justification_requests(parent_id, created_at DESC);
CREATE INDEX IF NOT EXISTS idx_justif_tenant ON justification_requests(tenant_id, status, created_at);
DROP INDEX IF EXISTS uq_justif_attendance_pendiente;
CREATE UNIQUE INDEX uq_justif_attendance_pendiente
    ON justification_requests(tenant_id, attendance_id) WHERE status = 'PENDIENTE';

-- Institution-scoped notification keys also apply to databases created before this migration.
ALTER TABLE notification_inbox DROP CONSTRAINT IF EXISTS notification_inbox_idempotency_key_key;
-- Resolve historical duplicates before the institution-scoped unique key is enforced.
WITH ranked AS (
    SELECT id, ROW_NUMBER() OVER (PARTITION BY tenant_id, idempotency_key
                                  ORDER BY created_at, id) AS ordinal
    FROM notification_inbox
    WHERE tenant_id IS NOT NULL AND idempotency_key IS NOT NULL
)
DELETE FROM notification_inbox AS n USING ranked
WHERE n.id = ranked.id AND ranked.ordinal > 1;
-- A stale non-unique index with the same name would make the statement below a no-op.
DROP INDEX IF EXISTS uq_inbox_tenant_idempotency;
CREATE UNIQUE INDEX IF NOT EXISTS uq_inbox_tenant_idempotency
    ON notification_inbox(tenant_id, idempotency_key);

-- Preserve historical duplicate replies, while retaining only one canonical reply.
ALTER TABLE notification_responses ADD COLUMN IF NOT EXISTS is_canonical BOOLEAN NOT NULL DEFAULT TRUE;
WITH ranked AS (
    SELECT id, row_number() OVER (
        PARTITION BY tenant_id, notification_id, responder_user_id ORDER BY created_at, id
    ) AS position FROM notification_responses WHERE is_canonical
)
UPDATE notification_responses SET is_canonical=FALSE
WHERE id IN (SELECT id FROM ranked WHERE position > 1);
CREATE UNIQUE INDEX IF NOT EXISTS uq_response_tenant_notification_user
    ON notification_responses(tenant_id, notification_id, responder_user_id) WHERE is_canonical;

-- Ingestion retries share one canonical event. Historical events keep NULL keys.
ALTER TABLE notification_events ADD COLUMN IF NOT EXISTS ingestion_key TEXT;
CREATE UNIQUE INDEX IF NOT EXISTS uq_events_tenant_ingestion
    ON notification_events(tenant_id, ingestion_key);
-- No hay INSERT de usuarios, instituciones, chats ni avisos de demostración.
-- engagement_stats is derived; repeated values live in normalized child tables.
-- Esas dos tablas antiguas no se crean ni se eliminan de bases existentes aquí.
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
COMMENT ON TABLE public.mobile_devices IS 'Global account credentials: installation belongs to user_id, independent of institution selection. Institutional data remains tenant scoped.';
COMMENT ON TABLE public.mobile_sessions IS 'Global account credentials: session and refresh token belong to user_id; revocation applies across institution selections.';

COMMIT;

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
