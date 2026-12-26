package pe.edu.vallegrande.vgmsnotifications.infrastructure.persistence;

import pe.edu.vallegrande.vgmsnotifications.domain.model.NotificationInbox;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.ActiveProfiles;
import pe.edu.vallegrande.vgmsnotifications.domain.port.out.NotificationInboxRepositoryPort;
import reactor.test.StepVerifier;
import java.time.LocalDateTime;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;

@SpringBootTest
@ActiveProfiles("test")
@TestDatabaseAvailable
class InboxRepositoryIntegrationTest extends IntegrationTest {

    @Autowired
    private NotificationInboxRepositoryPort inboxRepository;

    @Test
    void adapterInsertsEventWithoutStudentAndPersistsAcknowledgmentOnUpdate() {
        UUID recipient = UUID.randomUUID();
        NotificationInbox inbox = NotificationInbox.create(recipient, null, null);
        inbox.setTenantId(UUID.randomUUID());
        inbox.setNotificationType("absence");
        inbox.setTitle("Attendance event");
        inbox.setBody("Absence registered");
        inbox.setChannel("web");
        inbox.setCategory("attendance");
        inbox.setCreatedAt(LocalDateTime.now(java.time.ZoneId.of("America/Lima")));

        NotificationInbox inserted = inboxRepository.save(inbox).contextWrite(context -> context.put(
                pe.edu.vallegrande.vgmsnotifications.infrastructure.security.RequestTenant.KEY, inbox.getTenantId())).block();
        assertThat(inserted).isNotNull();
        assertThat(inserted.getId()).isNotNull();
        assertThat(inserted.getStudentId()).isNull();
        assertThat(inserted.getIdempotencyKey()).startsWith("auto-");

        assertThat(inboxRepository.findById(inserted.getId()).contextWrite(context ->
                context.put(pe.edu.vallegrande.vgmsnotifications.infrastructure.security.RequestTenant.KEY, inserted.getTenantId())).block()).isNotNull();
        assertThat(inboxRepository.findById(inserted.getId()).contextWrite(context ->
                context.put(pe.edu.vallegrande.vgmsnotifications.infrastructure.security.RequestTenant.KEY, UUID.randomUUID())).block()).isNull();

        assertThat(inboxRepository.markAsReadByTenantIdAndRecipientId(
                UUID.randomUUID(), recipient, inserted.getId()).block()).isNull();
        assertThat(inboxRepository.markAsReadByTenantIdAndRecipientId(
                inserted.getTenantId(), UUID.randomUUID(), inserted.getId()).block()).isNull();
        assertThat(inboxRepository.markAsReadByTenantIdAndRecipientId(
                inserted.getTenantId(), recipient, inserted.getId()).block().getIsRead()).isTrue();

        inserted.markRead();
        inserted.acknowledge(null);
        StepVerifier.create(inboxRepository.save(inserted).contextWrite(context -> context.put(
                pe.edu.vallegrande.vgmsnotifications.infrastructure.security.RequestTenant.KEY, UUID.randomUUID())))
                .expectError(pe.edu.vallegrande.vgmsnotifications.domain.exception.NotificationNotFoundException.class).verify();
        NotificationInbox updated = inboxRepository.save(inserted).contextWrite(context -> context.put(
                pe.edu.vallegrande.vgmsnotifications.infrastructure.security.RequestTenant.KEY, inserted.getTenantId())).block();
        assertThat(updated.getIsRead()).isTrue();
        assertThat(updated.getIsAcknowledged()).isTrue();
        assertThat(updated.getAcknowledgedAt()).isNotNull();
    }

    @Test
    void adapterRoundTripsRoutingFieldsAndNormalizedTags() {
        UUID school = UUID.randomUUID();
        NotificationInbox inbox = NotificationInbox.create(UUID.randomUUID(), null, null);
        inbox.setSenderUserId(UUID.randomUUID());
        inbox.setStudentId(UUID.randomUUID());
        UUID conversationId = UUID.randomUUID();
        db.sql("INSERT INTO conversations (id, tenant_id, title, created_by) VALUES ($1,$2,$3,$4)")
                .bind(0, conversationId).bind(1, school).bind(2, "Notice context")
                .bind(3, inbox.getSenderUserId()).then().block();
        inbox.setConversationId(conversationId);
        inbox.setTenantId(school);
        inbox.setNotificationType("broadcast");
        inbox.setTitle("Notice");
        inbox.setBody("Important notice");
        inbox.setChannel("web");
        inbox.setCategory("general");
        inbox.setMetadata("{\"priority\":\"high\"}");
        inbox.setTags(new String[]{"family", "notice", null, "family", "quote\"slash\\"});
        inbox.setScheduledAt(LocalDateTime.now(java.time.ZoneId.of("America/Lima")).plusHours(1));
        inbox.setSummary("Reminder");
        inbox.setCreatedAt(LocalDateTime.now(java.time.ZoneId.of("America/Lima")));

        NotificationInbox loaded = inboxRepository.save(inbox).contextWrite(context -> context.put(
                pe.edu.vallegrande.vgmsnotifications.infrastructure.security.RequestTenant.KEY, inbox.getTenantId())).block();
        assertThat(loaded).isNotNull();
        assertThat(loaded.getTenantId()).isEqualTo(school);
        assertThat(loaded.getStudentId()).isEqualTo(inbox.getStudentId());
        assertThat(loaded.getConversationId()).isEqualTo(inbox.getConversationId());
        assertThat(loaded.getTags()).containsExactly(inbox.getTags());
        assertThat(loaded.getSummary()).isEqualTo("Reminder");
        var reloaded = inboxRepository.findById(loaded.getId()).contextWrite(context -> context.put(
                pe.edu.vallegrande.vgmsnotifications.infrastructure.security.RequestTenant.KEY, school)).block();
        assertThat(reloaded.getTags()).containsExactly(inbox.getTags());
        var listed = inboxRepository.findByTenantIdAndRecipientUserIdPaginated(school, inbox.getRecipientUserId(), 10, 0)
                .single().block();
        assertThat(listed.getTags()).containsExactly(inbox.getTags());
        assertThat(db.sql("SELECT count(*) FROM notification_inbox_tags WHERE notification_id=$1 AND tenant_id=$2")
                .bind(0,loaded.getId()).bind(1,school).map(row -> row.get(0,Long.class)).one().block()).isEqualTo(5L);
    }

    @Test
    void shouldSaveAndFindInbox() {
        UUID userId = UUID.randomUUID();
        NotificationInbox inbox = NotificationInbox.create(userId, null, null);
        inbox.setId(UUID.randomUUID());
        inbox.setTitle("Test Notification");
        inbox.setBody("Body content");
        inbox.setChannel("web");
        inbox.setCreatedAt(java.time.LocalDateTime.now(java.time.ZoneId.of("America/Lima")));

        db.sql("INSERT INTO notification_inbox (id, recipient_user_id, title, body, channel, is_read, created_at, tenant_id) " +
                        "VALUES ($1,$2,$3,$4,$5,$6,$7,gen_random_uuid())")
                .bind(0, inbox.getId())
                .bind(1, inbox.getRecipientUserId())
                .bind(2, inbox.getTitle())
                .bind(3, inbox.getBody())
                .bind(4, inbox.getChannel())
                .bind(5, inbox.getIsRead())
                .bind(6, inbox.getCreatedAt())
                .then()
                .block();

        db.sql("SELECT * FROM notification_inbox WHERE id = $1")
                .bind(0, inbox.getId())
                .map((row, meta) -> row.get("title", String.class))
                .one()
                .as(StepVerifier::create)
                .assertNext(title -> assertThat(title).isEqualTo("Test Notification"))
                .verifyComplete();
    }

    @Test
    void shouldCountUnreadByUser() {
        UUID userId = UUID.randomUUID();
        java.time.LocalDateTime now = java.time.LocalDateTime.now(java.time.ZoneId.of("America/Lima"));

        for (int i = 0; i < 3; i++) {
            db.sql("INSERT INTO notification_inbox (id, recipient_user_id, title, body, channel, is_read, created_at, tenant_id) " +
                            "VALUES ($1,$2,$3,$4,$5,$6,$7,gen_random_uuid())")
                    .bind(0, UUID.randomUUID())
                    .bind(1, userId)
                    .bind(2, "Notification " + i)
                    .bind(3, "Body " + i)
                    .bind(4, "web")
                    .bind(5, false)
                    .bind(6, now)
                    .then()
                    .block();
        }

        db.sql("SELECT COUNT(*) FROM notification_inbox WHERE recipient_user_id = $1 AND is_read = false")
                .bind(0, userId)
                .map(row -> row.get(0, Long.class))
                .one()
                .as(StepVerifier::create)
                .assertNext(count -> assertThat(count).isEqualTo(3L))
                .verifyComplete();
    }

    @Test
    void shouldMarkAsRead() {
        UUID id = UUID.randomUUID();
        UUID userId = UUID.randomUUID();
        db.sql("INSERT INTO notification_inbox (id, recipient_user_id, title, body, channel, is_read, created_at, tenant_id) " +
                        "VALUES ($1,$2,$3,$4,$5,$6,$7,gen_random_uuid())")
                .bind(0, id)
                .bind(1, userId)
                .bind(2, "Read me")
                .bind(3, "Body")
                .bind(4, "web")
                .bind(5, false)
                .bind(6, java.time.LocalDateTime.now(java.time.ZoneId.of("America/Lima")))
                .then()
                .block();

        db.sql("UPDATE notification_inbox SET is_read = true, read_at = NOW() WHERE id = $1")
                .bind(0, id)
                .then()
                .block();

        db.sql("SELECT is_read FROM notification_inbox WHERE id = $1")
                .bind(0, id)
                .map(row -> row.get("is_read", Boolean.class))
                .one()
                .as(StepVerifier::create)
                .assertNext(isRead -> assertThat(isRead).isTrue())
                .verifyComplete();
    }

    @Test
    void shouldCountByTenant() {
        UUID tenantId = UUID.randomUUID();
        UUID userId = UUID.randomUUID();
        java.time.LocalDateTime now = java.time.LocalDateTime.now(java.time.ZoneId.of("America/Lima"));

        db.sql("INSERT INTO notification_inbox (id, recipient_user_id, title, body, channel, is_read, tenant_id, created_at) " +
                        "VALUES ($1,$2,$3,$4,$5,$6,$7,$8)")
                .bind(0, UUID.randomUUID())
                .bind(1, userId)
                .bind(2, "Tenant notification")
                .bind(3, "Body")
                .bind(4, "web")
                .bind(5, false)
                .bind(6, tenantId)
                .bind(7, now)
                .then()
                .block();

        db.sql("SELECT COUNT(*) FROM notification_inbox WHERE tenant_id = $1")
                .bind(0, tenantId)
                .map(row -> row.get(0, Long.class))
                .one()
                .as(StepVerifier::create)
                .assertNext(count -> assertThat(count).isEqualTo(1L))
                .verifyComplete();
    }
}
