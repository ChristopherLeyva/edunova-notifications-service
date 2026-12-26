package pe.edu.vallegrande.vgmsnotifications.infrastructure.persistence;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.ActiveProfiles;
import pe.edu.vallegrande.vgmsnotifications.domain.model.NotificationInbox;
import pe.edu.vallegrande.vgmsnotifications.domain.model.NotificationReply;
import pe.edu.vallegrande.vgmsnotifications.domain.port.out.NotificationInboxRepositoryPort;
import pe.edu.vallegrande.vgmsnotifications.domain.port.out.NotificationResponseRepositoryPort;

import java.time.LocalDateTime;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;

@SpringBootTest
@ActiveProfiles("test")
@TestDatabaseAvailable
class NotificationReplyPersistenceIntegrationTest extends IntegrationTest {

    @Autowired private NotificationInboxRepositoryPort inboxRepository;
    @Autowired private NotificationResponseRepositoryPort replies;

    @Test
    void acknowledgmentWithoutTextRoundTripsThroughPhysicalSqlColumns() {
        UUID parent = UUID.randomUUID();
        UUID school = UUID.randomUUID();
        NotificationInbox notice = NotificationInbox.create(parent, null, null);
        notice.setTitle("Comunicado del colegio");
        notice.setBody("Por favor confirma la recepción.");
        notice.setNotificationType("comunicado");
        notice.setCategory("comunicado");
        notice.setChannel("web");
        notice.setTenantId(school);
        notice.setCreatedAt(LocalDateTime.now(java.time.ZoneId.of("America/Lima")));
        UUID noticeId = inboxRepository.save(notice).contextWrite(context -> context.put(
                pe.edu.vallegrande.vgmsnotifications.infrastructure.security.RequestTenant.KEY, notice.getTenantId())).block().getId();

        NotificationReply acknowledgment = new NotificationReply();
        acknowledgment.setNotificationId(noticeId);
        acknowledgment.setResponderUserId(parent);
        acknowledgment.setResponseType("acknowledged");
        acknowledgment.setTenantId(school);
        acknowledgment.setCreatedAt(LocalDateTime.now(java.time.ZoneId.of("America/Lima")));
        UUID replyId = replies.save(acknowledgment).contextWrite(context -> context.put(
                pe.edu.vallegrande.vgmsnotifications.infrastructure.security.RequestTenant.KEY, school)).block().getId();

        assertThat(replies.findByTenantIdAndNotificationId(school, noticeId).collectList().block())
                .singleElement().satisfies(saved -> {
                    assertThat(saved.getId()).isEqualTo(replyId);
                    assertThat(saved.getNotificationId()).isEqualTo(noticeId);
                    assertThat(saved.getResponderUserId()).isEqualTo(parent);
                    assertThat(saved.getTenantId()).isEqualTo(school);
                    assertThat(saved.getResponseText()).isNull();
                    assertThat(saved.getCreatedAt()).isNotNull();
                });

        UUID otherSchool = UUID.randomUUID();
        assertThat(replies.findByTenantIdAndNotificationId(otherSchool, noticeId).collectList().block()).isEmpty();
        assertThat(replies.countByTenantIdAndNotificationId(otherSchool, noticeId).block()).isZero();
        assertThat(replies.existsByTenantIdAndNotificationIdAndResponderUserId(otherSchool, noticeId, parent).block()).isFalse();

        acknowledgment.setResponseText("Recibido");
        replies.save(acknowledgment).contextWrite(context -> context.put(
                pe.edu.vallegrande.vgmsnotifications.infrastructure.security.RequestTenant.KEY, school)).block();
        acknowledgment.setResponseText(null);
        replies.save(acknowledgment).contextWrite(context -> context.put(
                pe.edu.vallegrande.vgmsnotifications.infrastructure.security.RequestTenant.KEY, school)).block();
        assertThat(replies.findByTenantIdAndNotificationId(school, noticeId).single().block().getResponseText()).isNull();
    }
    @Test
    void concurrentRepliesCreateExactlyOneCanonicalResponse() {
        UUID parent = UUID.randomUUID(), school = UUID.randomUUID();
        UUID notificationId = createNotice(school, parent, "concurrency-" + UUID.randomUUID()).getId();
        var inserted = reactor.core.publisher.Flux.range(0, 12).flatMap(index -> {
            var reply = new NotificationReply();
            reply.setNotificationId(notificationId);
            reply.setResponderUserId(parent);
            reply.setTenantId(school);
            reply.setResponseType("acknowledged");
            reply.setCreatedAt(LocalDateTime.now(java.time.ZoneId.of("America/Lima")));
            return replies.save(reply).contextWrite(context -> context.put(
                    pe.edu.vallegrande.vgmsnotifications.infrastructure.security.RequestTenant.KEY, school));
        }, 12).collectList().block();
        assertThat(inserted).hasSize(1);
        assertThat(replies.findByTenantIdAndNotificationId(school, notificationId).collectList().block()).hasSize(1);
    }

    @Test
    void theSameBusinessKeyIsIndependentBetweenInstitutions() {
        UUID parent = UUID.randomUUID();
        String key = "institution-key-" + UUID.randomUUID();
        NotificationInbox first = createNotice(UUID.randomUUID(), parent, key);
        NotificationInbox second = createNotice(UUID.randomUUID(), parent, key);
        assertThat(first.getId()).isNotEqualTo(second.getId());
        assertThat(inboxRepository.findByIdempotencyKey(key)
                .contextWrite(context -> context.put(
                        pe.edu.vallegrande.vgmsnotifications.infrastructure.security.RequestTenant.KEY,
                        first.getTenantId())).block().getId()).isEqualTo(first.getId());
        assertThat(inboxRepository.findByIdempotencyKey(key)
                .contextWrite(context -> context.put(
                        pe.edu.vallegrande.vgmsnotifications.infrastructure.security.RequestTenant.KEY,
                        second.getTenantId())).block().getId()).isEqualTo(second.getId());
    }

    private NotificationInbox createNotice(UUID school, UUID parent, String key) {
        var notice = NotificationInbox.create(parent, null, null);
        notice.setTitle("Security test notification");
        notice.setBody("Disposable database fixture");
        notice.setNotificationType("general");
        notice.setCategory("general");
        notice.setChannel("web");
        notice.setTenantId(school);
        notice.setIdempotencyKey(key);
        notice.setCreatedAt(LocalDateTime.now(java.time.ZoneId.of("America/Lima")));
        return inboxRepository.save(notice).contextWrite(context -> context.put(
                pe.edu.vallegrande.vgmsnotifications.infrastructure.security.RequestTenant.KEY, notice.getTenantId())).block();
    }
}
