package pe.edu.vallegrande.vgmsnotifications.infrastructure.persistence;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import io.r2dbc.spi.ConnectionFactory;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.core.io.ClassPathResource;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.r2dbc.connection.init.ConnectionFactoryInitializer;
import org.springframework.r2dbc.connection.init.ResourceDatabasePopulator;
import org.springframework.r2dbc.connection.init.ScriptUtils;
import reactor.test.StepVerifier;

/** Executes the shipped migration against actual PostgreSQL, including legacy data. */
class NormalizedCollectionsIntegrationTest extends IntegrationTest {
    @Autowired private ConnectionFactory connections;

    @Test
    void migrationPreservesLegacyValuesAndRefusesToGuessMissingTenants() {
        UUID tenant = UUID.randomUUID(), actor = UUID.randomUUID(), other = UUID.randomUUID();
        UUID conversation = UUID.randomUUID(), notice = UUID.randomUUID(), orphan = UUID.randomUUID();
        db.sql("ALTER TABLE conversations ADD COLUMN participants UUID[], ADD COLUMN student_ids UUID[]").then().block();
        db.sql("ALTER TABLE notification_inbox ADD COLUMN tags TEXT[]").then().block();
        db.sql("INSERT INTO conversations(id,tenant_id,title,created_by,participants,student_ids) VALUES ($1,$2,'Migration',$3,$4,$5)")
                .bind(0,conversation).bind(1,tenant).bind(2,actor)
                .bind(3,new UUID[]{other,actor,other}).bind(4,new UUID[]{actor,other}).then().block();
        db.sql("INSERT INTO notification_inbox(id,tenant_id,recipient_user_id,title,body,tags) VALUES ($1,$2,$3,'Migration','Preserved',$4)")
                .bind(0,notice).bind(1,tenant).bind(2,actor)
                .bind(3,new String[]{"first",null,"first","quote\"slash\\"}).then().block();
        // Simulate the old nullable schema only inside this isolated legacy-migration test.
        db.sql("ALTER TABLE conversations ALTER COLUMN tenant_id DROP NOT NULL").then().block();
        db.sql("INSERT INTO conversations(id,title,created_by,participants) VALUES ($1,'Unscoped',$2,$3)")
                .bind(0,orphan).bind(1,actor).bind(2,new UUID[]{actor}).then().block();
        try {
            assertThatThrownBy(this::migrate).hasStackTraceContaining("Assign a verified tenant");
            assertThat(columnCount()).isEqualTo(3L);
            assertThat(db.sql("SELECT count(*) FROM conversation_participants WHERE conversation_id=$1")
                    .bind(0,conversation).map(row -> row.get(0,Long.class)).one().block()).isZero();
            db.sql("DELETE FROM conversations WHERE id=$1").bind(0,orphan).then().block();
            migrate();
            migrate();
            assertThat(columnCount()).isZero();
            assertThat(db.sql("SELECT participant_user_id FROM conversation_participants WHERE conversation_id=$1 ORDER BY position")
                    .bind(0,conversation).map(row -> row.get(0,UUID.class)).all().collectList().block()).containsExactly(other,actor);
            assertThat(db.sql("SELECT student_id FROM conversation_students WHERE conversation_id=$1 ORDER BY position")
                    .bind(0,conversation).map(row -> row.get(0,UUID.class)).all().collectList().block()).containsExactly(actor,other);
            assertThat(db.sql("SELECT tag FROM notification_inbox_tags WHERE notification_id=$1 ORDER BY position")
                    .bind(0,notice).map(row -> java.util.Optional.ofNullable(row.get(0,String.class)))
                    .all().collectList().block()).containsExactly(java.util.Optional.of("first"),java.util.Optional.empty(),
                            java.util.Optional.of("first"),java.util.Optional.of("quote\"slash\\"));
            assertThat(db.sql("SELECT bool_and(reltuples>=0) FROM pg_class WHERE oid IN ('notification_queue'::regclass,'notification_events'::regclass)")
                    .map(row -> row.get(0,Boolean.class)).one().block()).isTrue();
        } finally {
            db.sql("DELETE FROM conversations WHERE id=$1").bind(0,orphan).then().block();
            // Return the shared test database to the current schema even if an assertion fails.
            migrate();
            db.sql("ALTER TABLE conversations ALTER COLUMN tenant_id SET NOT NULL").then().block();
        }
    }

    @Test
    void childRelationsRejectOtherTenantsAndCascadeWithTheirOwner() {
        UUID id = UUID.randomUUID(), tenant = UUID.randomUUID(), actor = UUID.randomUUID();
        db.sql("INSERT INTO conversations(id,tenant_id,title,created_by) VALUES ($1,$2,'Relations',$3)")
                .bind(0,id).bind(1,tenant).bind(2,actor).then().block();
        for (String table : new String[]{"conversation_participants","conversation_students"}) {
            String member = table.equals("conversation_participants") ? "participant_user_id" : "student_id";
            StepVerifier.create(db.sql("INSERT INTO " + table + "(conversation_id,tenant_id," + member + ",position) VALUES ($1,$2,$3,0)")
                    .bind(0,id).bind(1,UUID.randomUUID()).bind(2,actor).then())
                    .expectError(DataIntegrityViolationException.class).verify();
            db.sql("INSERT INTO " + table + "(conversation_id,tenant_id," + member + ",position) VALUES ($1,$2,$3,0)")
                    .bind(0,id).bind(1,tenant).bind(2,actor).then().block();
        }
        UUID notice = UUID.randomUUID();
        db.sql("INSERT INTO notification_inbox(id,tenant_id,recipient_user_id,title,body) VALUES ($1,$2,$3,'Relations','Tags')")
                .bind(0,notice).bind(1,tenant).bind(2,actor).then().block();
        StepVerifier.create(db.sql("INSERT INTO notification_inbox_tags(notification_id,tenant_id,position,tag) VALUES ($1,$2,0,'wrong')")
                .bind(0,notice).bind(1,UUID.randomUUID()).then()).expectError(DataIntegrityViolationException.class).verify();
        db.sql("INSERT INTO notification_inbox_tags(notification_id,tenant_id,position,tag) VALUES ($1,$2,0,'owned')")
                .bind(0,notice).bind(1,tenant).then().block();
        db.sql("DELETE FROM notification_inbox WHERE id=$1").bind(0,notice).then().block();
        db.sql("DELETE FROM conversations WHERE id=$1").bind(0,id).then().block();
        for (String table : new String[]{"conversation_participants","conversation_students"}) {
            assertThat(db.sql("SELECT count(*) FROM " + table + " WHERE conversation_id=$1")
                    .bind(0,id).map(row -> row.get(0,Long.class)).one().block()).isZero();
        }
        assertThat(db.sql("SELECT count(*) FROM notification_inbox_tags WHERE notification_id=$1")
                .bind(0,notice).map(row -> row.get(0,Long.class)).one().block()).isZero();
    }

    @Test
    void queueAndEventStatesAcceptOnlyTheirOwnLifecycle() {
        for (String state : new String[]{"PENDING","SENT","FAILED"}) queue(state).block();
        for (String state : new String[]{"PENDING","PROCESSED","FAILED"}) event(state).block();
        for (String invalid : new String[]{null, "", "pending", "UNKNOWN", "PROCESSED"}) {
            StepVerifier.create(queue(invalid)).expectError(DataIntegrityViolationException.class).verify();
        }
        for (String invalid : new String[]{null, "", "pending", "UNKNOWN", "SENT"}) {
            StepVerifier.create(event(invalid)).expectError(DataIntegrityViolationException.class).verify();
        }
    }

    private reactor.core.publisher.Mono<Void> queue(String state) {
        var statement = db.sql("INSERT INTO notification_queue(recipient_id,channel,notification_type,status,tenant_id) VALUES ($1,'web','test',$2,gen_random_uuid())")
                .bind(0,UUID.randomUUID());
        return (state == null ? statement.bindNull(1,String.class) : statement.bind(1,state)).then();
    }
    private reactor.core.publisher.Mono<Void> event(String state) {
        var statement = db.sql("INSERT INTO notification_events(event_type,source_service,payload,status,tenant_id) VALUES ('TEST','test','{}',$1,gen_random_uuid())");
        return (state == null ? statement.bindNull(0,String.class) : statement.bind(0,state)).then();
    }
    private long columnCount() {
        return db.sql("SELECT count(*) FROM information_schema.columns WHERE table_schema='public' AND ((table_name='conversations' AND column_name IN ('participants','student_ids')) OR (table_name='notification_inbox' AND column_name='tags'))")
                .map(row -> row.get(0,Long.class)).one().block();
    }
    private void migrate() {
        var populator = new ResourceDatabasePopulator(new ClassPathResource("database/migrations/20261121_normalize_collections_and_states.sql"));
        populator.setSeparator(ScriptUtils.EOF_STATEMENT_SEPARATOR);
        var initializer = new ConnectionFactoryInitializer();
        initializer.setConnectionFactory(connections);
        initializer.setDatabasePopulator(populator);
        initializer.afterPropertiesSet();
    }
}
