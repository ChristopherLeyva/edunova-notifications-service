package pe.edu.vallegrande.vgmsnotifications.infrastructure.persistence;

import static org.assertj.core.api.Assertions.assertThat;

import io.r2dbc.spi.ConnectionFactory;
import java.time.LocalDateTime;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.core.io.ClassPathResource;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.r2dbc.connection.init.ConnectionFactoryInitializer;
import org.springframework.r2dbc.connection.init.ResourceDatabasePopulator;
import org.springframework.r2dbc.connection.init.ScriptUtils;
import pe.edu.vallegrande.vgmsnotifications.domain.model.NotificationEvent;
import pe.edu.vallegrande.vgmsnotifications.domain.port.out.NotificationEventRepositoryPort;
import reactor.test.StepVerifier;

/** Exercises the actual production DDL, not a separate test-only table layout. */
class OfficialSchemaIntegrationTest extends IntegrationTest {
    @Autowired private ConnectionFactory connections;
    @Autowired private NotificationEventRepositoryPort events;

    @Test
    void messageCountTracksRowsAndCannotBeOverwrittenByStaleConversationState() {
        UUID tenant = UUID.randomUUID(), conversation = UUID.randomUUID(), actor = UUID.randomUUID(), message = UUID.randomUUID();
        db.sql("INSERT INTO conversations(id,tenant_id,title,created_by,message_count) VALUES($1,$2,'Counter test',$3,99)")
                .bind(0, conversation).bind(1, tenant).bind(2, actor).then().block();
        assertMessageCount(conversation, 0);
        db.sql("INSERT INTO conversation_messages(id,tenant_id,conversation_id,sender_user_id,body) VALUES($1,$2,$3,$4,'Hello')")
                .bind(0, message).bind(1, tenant).bind(2, conversation).bind(3, actor).then().block();
        assertMessageCount(conversation, 1);
        db.sql("UPDATE conversations SET message_count=999 WHERE id=$1").bind(0, conversation).then().block();
        assertMessageCount(conversation, 1);
        db.sql("UPDATE conversation_messages SET deleted_at=now() WHERE id=$1").bind(0, message).then().block();
        assertMessageCount(conversation, 0);
        db.sql("UPDATE conversation_messages SET deleted_at=NULL WHERE id=$1").bind(0, message).then().block();
        assertMessageCount(conversation, 1);
        db.sql("DELETE FROM conversation_messages WHERE id=$1").bind(0, message).then().block();
        assertMessageCount(conversation, 0);
    }

    private void assertMessageCount(UUID conversation, int expected) {
        assertThat(db.sql("SELECT message_count FROM conversations WHERE id=$1").bind(0, conversation)
                .map(row -> row.get(0, Integer.class)).one().block()).isEqualTo(expected);
    }

    @Test
    void everyTenantScopedTableRequiresOwnership() {
        assertThat(db.sql("SELECT count(*) FROM information_schema.columns WHERE table_schema='public' AND column_name='tenant_id' AND is_nullable='YES'")
                .map(row -> row.get(0, Long.class)).one().block()).isZero();
    }

    @org.junit.jupiter.params.ParameterizedTest
    @org.junit.jupiter.params.provider.ValueSource(booleans = {false, true})
    void legacyHistoryQueueTenantLinksAreRepairedWithoutMovingOrDeletingHistory(boolean canonicalSchema) {
        UUID tenant = UUID.randomUUID(), otherTenant = UUID.randomUUID(), queue = UUID.randomUUID();
        UUID validHistory = UUID.randomUUID(), invalidHistory = UUID.randomUUID(), recipient = UUID.randomUUID();
        db.sql("ALTER TABLE notification_history DROP CONSTRAINT fk_history_queue_tenant").then().block();
        db.sql("INSERT INTO notification_queue(id,tenant_id,recipient_id,channel,notification_type) VALUES($1,$2,$3,'web','general')")
                .bind(0, queue).bind(1, tenant).bind(2, recipient).then().block();
        String insert = "INSERT INTO notification_history(id,queue_id,tenant_id,recipient_id,channel,title,body) VALUES($1,$2,$3,$4,'web','Legacy','Preserved evidence')";
        db.sql(insert).bind(0, validHistory).bind(1, queue).bind(2, tenant).bind(3, recipient).then().block();
        db.sql(insert).bind(0, invalidHistory).bind(1, queue).bind(2, otherTenant).bind(3, recipient).then().block();
        db.sql("ALTER TABLE notification_history ADD CONSTRAINT fk_history_queue_tenant FOREIGN KEY(queue_id,tenant_id) REFERENCES notification_queue(id,tenant_id) ON DELETE SET NULL (queue_id) NOT VALID")
                .then().block();
        for (int repeat = 0; repeat < 2; repeat++) {
            if (canonicalSchema) applySchema();
            else {
                var populator = new ResourceDatabasePopulator(new ClassPathResource(
                        "database/migrations/20261125_validate_history_queue_tenant.sql"));
                populator.setSeparator(ScriptUtils.EOF_STATEMENT_SEPARATOR);
                populator.populate(connections).block();
            }
        }
        assertThat(db.sql("SELECT convalidated FROM pg_constraint WHERE conrelid='public.notification_history'::regclass AND conname='fk_history_queue_tenant'")
                .map(row -> row.get(0, Boolean.class)).one().block()).isTrue();
        assertThat(db.sql("SELECT count(*) FROM notification_history WHERE id=$1 AND queue_id IS NULL AND tenant_id=$2 AND body='Preserved evidence'")
                .bind(0, invalidHistory).bind(1, otherTenant).map(row -> row.get(0, Long.class)).one().block()).isEqualTo(1);
        assertThat(db.sql("SELECT queue_id FROM notification_history WHERE id=$1").bind(0, validHistory)
                .map(row -> row.get(0, UUID.class)).one().block()).isEqualTo(queue);
        StepVerifier.create(db.sql("UPDATE notification_history SET queue_id=$2 WHERE id=$1")
                .bind(0, invalidHistory).bind(1, queue).then()).expectError(DataIntegrityViolationException.class).verify();
        db.sql("DELETE FROM notification_queue WHERE id=$1").bind(0, queue).then().block();
        assertThat(db.sql("SELECT count(*) FROM notification_history WHERE id=$1 AND queue_id IS NULL AND tenant_id=$2")
                .bind(0, validHistory).bind(1, tenant).map(row -> row.get(0, Long.class)).one().block()).isEqualTo(1);
    }

    @Test
    void broadcastStatusesMatchTheServiceLifecycleAndRejectUnknownValues() {
        UUID id = UUID.randomUUID();
        db.sql("INSERT INTO broadcast_messages(id,sender_user_id,sender_role,segment_type,notification_type,tenant_id) VALUES($1,$2,'DIRECTOR','all','notice',gen_random_uuid())")
                .bind(0, id).bind(1, UUID.randomUUID()).then().block();
        for (String status : java.util.List.of("PENDING", "SENT", "FAILED", "REPLAYED")) {
            db.sql("UPDATE broadcast_messages SET status=$2 WHERE id=$1")
                    .bind(0, id).bind(1, status).then().block();
        }
        for (String status : java.util.List.of("", "sent", "UNKNOWN", "PROCESSED")) {
            StepVerifier.create(db.sql("UPDATE broadcast_messages SET status=$2 WHERE id=$1")
                    .bind(0, id).bind(1, status).then())
                    .expectError(DataIntegrityViolationException.class).verify();
        }
        applySchema();
        assertThat(db.sql("SELECT status FROM broadcast_messages WHERE id=$1").bind(0, id)
                .map(row -> row.get("status", String.class)).one().block()).isEqualTo("REPLAYED");
    }

    @Test
    void historyLifecycleRejectsInvalidInsertAndUpdateValues() {
        UUID id = UUID.randomUUID(), recipient = UUID.randomUUID();
        db.sql("INSERT INTO notification_history(id,recipient_id,channel,title,body,tenant_id) VALUES($1,$2,'web','Notice','Body',gen_random_uuid())")
                .bind(0,id).bind(1,recipient).then().block();
        assertThat(db.sql("SELECT status FROM notification_history WHERE id=$1").bind(0,id)
                .map(row -> row.get(0,String.class)).one().block()).isEqualTo("SENT");
        for (String status : java.util.List.of("PENDING", "SENT", "FAILED")) {
            db.sql("UPDATE notification_history SET status=$2 WHERE id=$1").bind(0,id).bind(1,status).then().block();
        }
        for (String status : java.util.List.of("", "sent", "UNKNOWN", "PROCESSED", "REPLAYED")) {
            StepVerifier.create(db.sql("UPDATE notification_history SET status=$2 WHERE id=$1")
                    .bind(0,id).bind(1,status).then()).expectError(DataIntegrityViolationException.class).verify();
            StepVerifier.create(db.sql("INSERT INTO notification_history(recipient_id,channel,title,body,status,tenant_id) VALUES($1,'web','Notice','Body',$2,gen_random_uuid())")
                    .bind(0,recipient).bind(1,status).then()).expectError(DataIntegrityViolationException.class).verify();
        }
        StepVerifier.create(db.sql("UPDATE notification_history SET status=NULL WHERE id=$1").bind(0,id).then())
                .expectError(DataIntegrityViolationException.class).verify();
        applyIndexMigration();
        applyIndexMigration();
        assertThat(db.sql("SELECT status FROM notification_history WHERE id=$1").bind(0,id)
                .map(row -> row.get(0,String.class)).one().block()).isEqualTo("FAILED");
    }

    @Test
    void everyReportedCompositeForeignKeyHasAValidFullPrefixIndex() {
        assertThat(db.sql("""
                SELECT c.conname FROM pg_constraint c
                WHERE c.conname IN ('fk_messages_conversation_tenant','fk_history_queue_tenant',
                    'fk_inbox_conversation_tenant','fk_responses_notification_tenant',
                    'conversation_students_conversation_id_tenant_id_fkey',
                    'notification_inbox_tags_notification_id_tenant_id_fkey','fk_sessions_device_owner')
                AND NOT EXISTS (SELECT 1 FROM pg_index i WHERE i.indrelid=c.conrelid
                    AND i.indisvalid AND i.indisready AND i.indpred IS NULL
                    AND i.indnkeyatts >= cardinality(c.conkey)
                    AND ARRAY(SELECT i.indkey[n] FROM generate_series(0,cardinality(c.conkey)-1) n)=c.conkey)
                """).map(row -> row.get(0,String.class)).all().collectList().block()).isEmpty();
        assertThat(db.sql("SELECT count(*) FROM pg_constraint WHERE conname IN ('fk_messages_conversation_tenant','fk_history_queue_tenant','fk_inbox_conversation_tenant','fk_responses_notification_tenant','conversation_students_conversation_id_tenant_id_fkey','notification_inbox_tags_notification_id_tenant_id_fkey','fk_sessions_device_owner')")
                .map(row -> row.get(0,Long.class)).one().block()).isEqualTo(7);
    }

    @Test
    void retryIndexUsesDueTimeAsAKeyAndMigrationCollectsAllTableStatistics() {
        applyIndexMigration();
        assertThat(db.sql("""
                SELECT array_to_string(ARRAY(SELECT a.attname FROM unnest(i.indkey) WITH ORDINALITY k(attnum,pos)
                  JOIN pg_attribute a ON a.attrelid=i.indrelid AND a.attnum=k.attnum
                  WHERE k.pos<=i.indnkeyatts ORDER BY k.pos), ',') AS keys,
                  pg_get_expr(i.indpred,i.indrelid) AS predicate
                FROM pg_index i WHERE i.indexrelid='idx_queue_retry_due'::regclass
                """).map(row -> java.util.List.of(row.get("keys",String.class),row.get("predicate",String.class)))
                .one().block()).satisfies(parts -> {
                    assertThat(parts.get(0)).isEqualTo("status,created_at,next_retry_at");
                    assertThat(parts.get(1)).contains("tenant_id IS NOT NULL");
                });
        assertThat(db.sql("SELECT relname FROM pg_class WHERE relnamespace='public'::regnamespace AND relkind='r' AND reltuples<0")
                .map(row -> row.get(0,String.class)).all().collectList().block()).isEmpty();
    }

    private void applyIndexMigration() {
        var populator = new ResourceDatabasePopulator(new ClassPathResource("database/migrations/20261123_history_states_and_indexes.sql"));
        populator.setSeparator(ScriptUtils.EOF_STATEMENT_SEPARATOR);
        var initializer = new ConnectionFactoryInitializer();
        initializer.setConnectionFactory(connections);
        initializer.setDatabasePopulator(populator);
        initializer.afterPropertiesSet();
    }

    @Test
    void queueRejectsUnsupportedChannelsAndPriorities() {
        for (String channel : java.util.List.of("web", "externo", "ambos")) {
            for (String priority : java.util.List.of("normal", "urgente", "alta", "media", "baja")) {
                db.sql("INSERT INTO notification_queue(recipient_id,channel,notification_type,priority,tenant_id) VALUES($1,$2,'notice',$3,gen_random_uuid())")
                        .bind(0,UUID.randomUUID()).bind(1,channel).bind(2,priority).then().block();
            }
        }
        for (String invalid : java.util.List.of("", " ", "UNKNOWN", "WEB", "normal ")) {
            StepVerifier.create(db.sql("INSERT INTO notification_queue(recipient_id,channel,notification_type,tenant_id) VALUES($1,$2,'notice',gen_random_uuid())")
                    .bind(0,UUID.randomUUID()).bind(1,invalid).then()).expectError(DataIntegrityViolationException.class).verify();
            StepVerifier.create(db.sql("INSERT INTO notification_queue(recipient_id,channel,notification_type,priority,tenant_id) VALUES($1,'web','notice',$2,gen_random_uuid())")
                    .bind(0,UUID.randomUUID()).bind(1,invalid).then()).expectError(DataIntegrityViolationException.class).verify();
        }
    }

    private UUID conversation(UUID tenant, UUID actor) {
        UUID id = UUID.randomUUID();
        db.sql("INSERT INTO conversations (id,tenant_id,title,created_by) VALUES ($1,$2,$3,$4)")
                .bind(0, id).bind(1, tenant).bind(2, "Institutional conversation")
                .bind(3, actor).then().block();
        db.sql("INSERT INTO conversation_participants(conversation_id,tenant_id,participant_user_id,position) VALUES ($1,$2,$3,0)")
                .bind(0,id).bind(1,tenant).bind(2,actor).then().block();
        return id;
    }

    private long rows(String table, UUID id) {
        return db.sql("SELECT count(*) FROM " + table + " WHERE id=$1")
                .bind(0, id).map(row -> row.get(0, Long.class)).one().block();
    }

    @Test
    void restartingInitializationKeepsExistingConversationAndDoesNotCreateUnusedCatalogs() {
        UUID id = conversation(UUID.randomUUID(), UUID.randomUUID());
        applySchema();

        assertThat(rows("conversations", id)).isEqualTo(1);
        assertThat(db.sql("SELECT count(*) FROM pg_tables WHERE schemaname='public'")
                .map(row -> row.get(0, Long.class)).one().block()).isEqualTo(15L);
    }

    @Test
    void editingSoftDeletionRestorationAndPurgeKeepTheExpectedRelations() {
        UUID tenant = UUID.randomUUID(), actor = UUID.randomUUID();
        UUID id = conversation(tenant, actor), message = UUID.randomUUID(), notice = UUID.randomUUID();
        db.sql("INSERT INTO conversation_messages (id,conversation_id,tenant_id,sender_user_id,body,source) VALUES ($1,$2,$3,$4,$5,$6)")
                .bind(0, message).bind(1, id).bind(2, tenant).bind(3, actor)
                .bind(4, "Original").bind(5, "mobile").then().block();
        db.sql("INSERT INTO notification_inbox (id,tenant_id,recipient_user_id,conversation_id,title,body) VALUES ($1,$2,$3,$4,$5,$6)")
                .bind(0, notice).bind(1, tenant).bind(2, actor).bind(3, id)
                .bind(4, "Notice").bind(5, "Historical notice").then().block();
        db.sql("UPDATE conversation_messages SET body='Edited',edited_at=NOW(),deleted_at=NOW(),deleted_by=$2,record_status='I' WHERE id=$1")
                .bind(0, message).bind(1, actor).then().block();
        assertThat(rows("conversation_messages", message)).isEqualTo(1);
        db.sql("UPDATE conversation_messages SET deleted_at=NULL,deleted_by=NULL,record_status='A' WHERE id=$1")
                .bind(0, message).then().block();
        assertThat(db.sql("SELECT body FROM conversation_messages WHERE id=$1 AND deleted_at IS NULL AND edited_at IS NOT NULL")
                .bind(0, message).map(row -> row.get("body", String.class)).one().block()).isEqualTo("Edited");

        db.sql("UPDATE conversations SET is_active=FALSE,deleted_at=NOW(),deleted_by=$2,record_status='I' WHERE id=$1")
                .bind(0, id).bind(1, actor).then().block();
        assertThat(rows("conversation_messages", message)).isEqualTo(1);
        db.sql("UPDATE conversations SET is_active=TRUE,deleted_at=NULL,deleted_by=NULL,record_status='A' WHERE id=$1")
                .bind(0, id).then().block();
        assertThat(rows("conversations", id)).isEqualTo(1);

        db.sql("DELETE FROM conversations WHERE id=$1").bind(0, id).then().block();
        assertThat(rows("conversation_messages", message)).isZero();
        assertThat(db.sql("SELECT count(*) FROM notification_inbox WHERE id=$1 AND tenant_id=$2 AND conversation_id IS NULL")
                .bind(0, notice).bind(1, tenant).map(row -> row.get(0, Long.class)).one().block()).isEqualTo(1L);
    }

    @Test
    void messageAndInboxCannotReferenceAConversationFromAnotherInstitution() {
        UUID actor = UUID.randomUUID(), id = conversation(UUID.randomUUID(), actor);
        StepVerifier.create(db.sql("INSERT INTO conversation_messages (conversation_id,tenant_id,sender_user_id,body) VALUES ($1,$2,$3,$4)")
                        .bind(0, id).bind(1, UUID.randomUUID()).bind(2, actor).bind(3, "Wrong institution").then())
                .expectError(DataIntegrityViolationException.class).verify();
        StepVerifier.create(db.sql("INSERT INTO notification_inbox (conversation_id,tenant_id,recipient_user_id,title,body) VALUES ($1,$2,$3,$4,$5)")
                        .bind(0, id).bind(1, UUID.randomUUID()).bind(2, actor).bind(3, "Wrong institution").bind(4, "Notice").then())
                .expectError(DataIntegrityViolationException.class).verify();
    }

    @Test
    void sessionsCannotUseAnotherUsersDeviceAndDevicePurgeClosesItsSessions() {
        UUID device = UUID.randomUUID(), owner = UUID.randomUUID(), session = UUID.randomUUID();
        db.sql("INSERT INTO mobile_devices (id,user_id,device_name,device_id,platform) VALUES ($1,$2,'Phone',$3,'android')")
                .bind(0, device).bind(1, owner).bind(2, UUID.randomUUID().toString()).then().block();
        StepVerifier.create(db.sql("INSERT INTO mobile_sessions (user_id,device_id,refresh_token,expires_at) VALUES ($1,$2,$3,NOW()+INTERVAL '1 day')")
                        .bind(0, UUID.randomUUID()).bind(1, device).bind(2, UUID.randomUUID().toString()).then())
                .expectError(DataIntegrityViolationException.class).verify();
        db.sql("INSERT INTO mobile_sessions (id,user_id,device_id,refresh_token,expires_at) VALUES ($1,$2,$3,$4,NOW()+INTERVAL '1 day')")
                .bind(0, session).bind(1, owner).bind(2, device).bind(3, UUID.randomUUID().toString()).then().block();
        db.sql("DELETE FROM mobile_devices WHERE id=$1").bind(0, device).then().block();
        assertThat(rows("mobile_sessions", session)).isZero();
    }

    @Test
    void queuePurgePreservesTheDeliveryHistory() {
        UUID queue = UUID.randomUUID(), history = UUID.randomUUID(), recipient = UUID.randomUUID();
        db.sql("INSERT INTO notification_queue(id,recipient_id,channel,notification_type,tenant_id) VALUES($1,$2,'externo','general',gen_random_uuid())")
                .bind(0, queue).bind(1, recipient).then().block();
        db.sql("INSERT INTO notification_history(id,queue_id,recipient_id,channel,title,body,tenant_id) VALUES($1,$2,$3,'externo','Notice','History',(SELECT tenant_id FROM notification_queue WHERE id=$2))")
                .bind(0, history).bind(1, queue).bind(2, recipient).then().block();
        db.sql("DELETE FROM notification_queue WHERE id=$1").bind(0, queue).then().block();
        assertThat(db.sql("SELECT count(*) FROM notification_history WHERE id=$1 AND queue_id IS NULL")
                .bind(0, history).map(row -> row.get(0, Long.class)).one().block()).isEqualTo(1L);
    }

    @Test
    void queuedDeliveryHasOneHistoryEntryWithinItsInstitution() {
        UUID tenant = UUID.randomUUID(), queue = UUID.randomUUID(), recipient = UUID.randomUUID();
        db.sql("INSERT INTO notification_queue (id,tenant_id,recipient_id,channel,notification_type) VALUES ($1,$2,$3,'externo','general')")
                .bind(0, queue).bind(1, tenant).bind(2, recipient).then().block();
        String insert = """
                INSERT INTO notification_history (queue_id,tenant_id,recipient_id,channel,title,body)
                VALUES ($1,$2,$3,'externo','Notice','History')
                """;
        db.sql(insert).bind(0, queue).bind(1, tenant).bind(2, recipient).then().block();
        StepVerifier.create(db.sql(insert).bind(0, queue).bind(1, tenant).bind(2, recipient).then())
                .expectError(DataIntegrityViolationException.class).verify();
        StepVerifier.create(db.sql(insert).bind(0, queue).bind(1, UUID.randomUUID()).bind(2, recipient).then())
                .expectError(DataIntegrityViolationException.class).verify();
    }

    @Test
    void eventAdapterRoundTripsJsonbAndNullableProcessingFields() {
        var event = new NotificationEvent();
        event.setEventType("attendance");
        event.setSourceService("test");
        event.setPayload("{\"kind\":\"absence\"}");
        event.enqueue(3, java.time.LocalDateTime.now(java.time.ZoneId.of("America/Lima")));
        event.setTenantId(UUID.randomUUID());
        event.setCreatedAt(LocalDateTime.now(java.time.ZoneId.of("America/Lima")));
        events.save(event).block();
        event.markProcessed(java.time.LocalDateTime.now(java.time.ZoneId.of("America/Lima")));
        events.save(event).block();
        assertThat(events.findAllByTenantId(event.getTenantId()).blockFirst().getPayload()).contains("absence");
    }
    @Test
    void migrationKeepsHistoricalRepliesAndCanRunRepeatedly() {
        UUID tenant = UUID.randomUUID(), parent = UUID.randomUUID(), notification = UUID.randomUUID();
        UUID older = UUID.randomUUID(), newer = UUID.randomUUID();
        db.sql("INSERT INTO notification_inbox (id,tenant_id,recipient_user_id,title,body) VALUES ($1,$2,$3,'Migration test','History')")
                .bind(0, notification).bind(1, tenant).bind(2, parent).then().block();
        db.sql("DROP INDEX uq_response_tenant_notification_user").then().block();
        db.sql("INSERT INTO notification_responses (id,tenant_id,notification_id,responder_user_id,response_type,created_at) VALUES ($1,$2,$3,$4,'acknowledged',NOW()-INTERVAL '1 day'),($5,$2,$3,$4,'acknowledged',NOW())")
                .bind(0, older).bind(1, tenant).bind(2, notification).bind(3, parent).bind(4, newer).then().block();
        applySchema();
        applySchema();
        assertThat(rows("notification_responses", older)).isEqualTo(1);
        assertThat(rows("notification_responses", newer)).isEqualTo(1);
        assertThat(db.sql("SELECT id FROM notification_responses WHERE notification_id=$1 AND is_canonical")
                .bind(0, notification).map(row -> row.get("id", UUID.class)).all().collectList().block())
                .containsExactly(older);
    }

    private void applySchema() {
        var populator = new ResourceDatabasePopulator(new ClassPathResource("database/schema.sql"));
        populator.setSeparator(ScriptUtils.EOF_STATEMENT_SEPARATOR);
        var initializer = new ConnectionFactoryInitializer();
        initializer.setConnectionFactory(connections);
        initializer.setDatabasePopulator(populator);
        initializer.afterPropertiesSet();
    }
    @Test
    void repeatedConcurrentIngestionPersistsExactlyOneEventPerInstitution() {
        UUID school = UUID.randomUUID(), otherSchool = UUID.randomUUID();
        String marker = UUID.randomUUID().toString();
        reactor.core.publisher.Flux.range(0, 12).flatMap(index ->
                events.save(eventFixture(school, marker)), 12).collectList().block();
        events.save(eventFixture(otherSchool, marker)).block();
        assertThat(db.sql("SELECT count(*) FROM notification_events WHERE tenant_id=$1 AND payload->>'eventId'=$2")
                .bind(0, school).bind(1, marker).map(row -> row.get(0, Long.class)).one().block()).isEqualTo(1);
        assertThat(db.sql("SELECT count(*) FROM notification_events WHERE tenant_id=$1 AND payload->>'eventId'=$2")
                .bind(0, otherSchool).bind(1, marker).map(row -> row.get(0, Long.class)).one().block()).isEqualTo(1);
    }

    @Test
    void identicalPayloadsWithDifferentOperationKeysAreBothStored() {
        UUID tenant = UUID.randomUUID();
        String marker = UUID.randomUUID().toString();
        var first = eventFixture(tenant, marker);
        var second = eventFixture(tenant, marker);
        second.setIngestionKey("attendance:" + UUID.randomUUID());
        events.save(first).block();
        events.save(second).block();
        assertThat(db.sql("SELECT count(*) FROM notification_events WHERE tenant_id=$1 AND payload->>'eventId'=$2")
                .bind(0, tenant).bind(1, marker).map(row -> row.get(0, Long.class)).one().block()).isEqualTo(2);
    }

    @Test
    void anOperationKeyCannotBeReusedWithDifferentContent() {
        UUID tenant = UUID.randomUUID();
        String marker = UUID.randomUUID().toString();
        events.save(eventFixture(tenant, marker)).block();
        var conflict = eventFixture(tenant, marker);
        conflict.setPayload("{\"eventId\":\"" + UUID.randomUUID() + "\"}");
        StepVerifier.create(events.save(conflict)).expectErrorMatches(error -> error instanceof
                pe.edu.vallegrande.vgmsnotifications.domain.exception.BusinessException business
                && business.reason() == pe.edu.vallegrande.vgmsnotifications.domain.vo.FailureReason.CONFLICT).verify();
    }

    private NotificationEvent eventFixture(UUID school, String marker) {
        var event = new NotificationEvent();
        event.setEventType("ABSENCE");
        event.setSourceService("attendance");
        event.setIngestionKey("attendance:" + marker);
        event.setPayload("{\"eventId\":\"" + marker + "\"}");
        event.enqueue(3, java.time.LocalDateTime.now(java.time.ZoneId.of("America/Lima")));
        event.setTenantId(school);
        event.setCreatedAt(LocalDateTime.now(java.time.ZoneId.of("America/Lima")));
        return event;
    }
}
