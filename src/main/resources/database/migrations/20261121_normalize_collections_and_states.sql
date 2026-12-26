-- Backup first. Stop legacy Notifications writers before applying this migration.
-- The matching application version reads/writes normalized child relations.
BEGIN;
SET LOCAL lock_timeout = '10s';
SET LOCAL search_path = public, pg_catalog;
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
END;
$allowed_states$;

ANALYZE notification_queue;
ANALYZE notification_events;
ANALYZE conversation_participants;
ANALYZE conversation_students;
ANALYZE notification_inbox_tags;
COMMIT;
