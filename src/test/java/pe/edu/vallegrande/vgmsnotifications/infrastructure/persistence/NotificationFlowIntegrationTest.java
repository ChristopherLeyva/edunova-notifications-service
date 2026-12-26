package pe.edu.vallegrande.vgmsnotifications.infrastructure.persistence;

import java.time.LocalDateTime;
import java.util.List;
import java.util.UUID;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.ActiveProfiles;
import pe.edu.vallegrande.vgmsnotifications.domain.model.NotificationEvent;
import pe.edu.vallegrande.vgmsnotifications.domain.model.command.SendNotificationCommand;
import pe.edu.vallegrande.vgmsnotifications.domain.port.in.GetInboxUseCase;
import pe.edu.vallegrande.vgmsnotifications.domain.port.in.SendBroadcastUseCase;
import pe.edu.vallegrande.vgmsnotifications.domain.port.in.SendNotificationUseCase;
import pe.edu.vallegrande.vgmsnotifications.domain.port.out.CallerClientPort.Caller;
import pe.edu.vallegrande.vgmsnotifications.domain.port.out.NotificationEventRepositoryPort;
import pe.edu.vallegrande.vgmsnotifications.domain.port.out.NotificationHistoryRepositoryPort;
import pe.edu.vallegrande.vgmsnotifications.domain.port.out.NotificationQueueRepositoryPort;
import pe.edu.vallegrande.vgmsnotifications.domain.vo.UserProfile;
import pe.edu.vallegrande.vgmsnotifications.infrastructure.security.RequestTenant;
import reactor.core.publisher.Mono;
import reactor.util.context.Context;

import static org.assertj.core.api.Assertions.assertThat;

/** Recorrido real caso de uso → PostgreSQL → bandeja. */
@TestDatabaseAvailable
@SpringBootTest
@ActiveProfiles("test")
class NotificationFlowIntegrationTest extends IntegrationTest {

    @Autowired private SendNotificationUseCase sendNotification;
    @Autowired private GetInboxUseCase getInbox;
    @Autowired private SendBroadcastUseCase broadcast;
    @Autowired private NotificationQueueRepositoryPort queueRepository;
    @Autowired private NotificationHistoryRepositoryPort historyRepository;
    @Autowired private NotificationEventRepositoryPort eventRepository;

    private final UUID defaultSender = UUID.randomUUID();

    @org.junit.jupiter.api.BeforeEach
    void senderNameLookupIsOptional() {
        org.mockito.Mockito.lenient().when(userClient.getUser(org.mockito.ArgumentMatchers.any()))
                .thenReturn(Mono.empty());
    }

    private Mono<pe.edu.vallegrande.vgmsnotifications.domain.model.result.NotificationDeliveryResult> authenticatedSend(SendNotificationCommand command) {
        UUID sender = command.getSenderUserId() == null ? defaultSender : command.getSenderUserId();
        var auth = new org.springframework.security.authentication.UsernamePasswordAuthenticationToken(sender.toString(),
                null, java.util.List.of(new org.springframework.security.core.authority.SimpleGrantedAuthority("ROLE_GATEWAY")));
        return sendNotification.send(command).contextWrite(
                org.springframework.security.core.context.ReactiveSecurityContextHolder.withAuthentication(auth));
    }

    @Test
    void concurrentIndividualSendsReturnTheSameReceiptWithoutDuplicatingProjections() {
        UUID school = UUID.randomUUID();
        UUID recipient = UUID.randomUUID();
        authorizeRecipient(recipient, school);
        var request = new SendNotificationCommand(recipient, null, "general", "Concurrent delivery",
                "ambos", "normal", "Notice", null, UUID.randomUUID().toString());

        var receipts = Mono.zip(
                authenticatedSend(request).contextWrite(Context.of(RequestTenant.KEY, school)),
                authenticatedSend(request).contextWrite(Context.of(RequestTenant.KEY, school))).block();

        assertThat(receipts.getT2().getNotificationId()).isEqualTo(receipts.getT1().getNotificationId());
        assertThat(rowCount("notification_inbox", school)).isEqualTo(1);
        assertThat(rowCount("notification_history", school)).isEqualTo(1);
        assertThat(rowCount("notification_queue", school)).isEqualTo(1);
        assertThat(rowCount("conversations", school)).isEqualTo(1);
    }

    @Test
    void replayAfterSuccessfulSendReturnsSameReceiptAndKeepsOneRowPerProjection() {
        UUID tenant = UUID.randomUUID();
        UUID recipient = UUID.randomUUID();
        authorizeRecipient(recipient, tenant);
        var command = new SendNotificationCommand(recipient, null, "general", "Sequential replay",
                "ambos", "normal", "Notice", null, UUID.randomUUID().toString());
        var scope = Context.of(RequestTenant.KEY, tenant);

        var first = authenticatedSend(command).contextWrite(scope).block();
        var replay = authenticatedSend(command).contextWrite(scope).block();

        assertThat(first.getNotificationId()).isNotNull().isEqualTo(replay.getNotificationId());
        assertThat(rowCount("notification_inbox", tenant)).isEqualTo(1);
        assertThat(rowCount("notification_history", tenant)).isEqualTo(1);
        assertThat(rowCount("notification_queue", tenant)).isEqualTo(1);
        assertThat(rowCount("conversations", tenant)).isEqualTo(1);
    }

    @Test
    void concurrentBroadcastRetriesReturnTheSameAuditAndDeliverOncePerRecipient() {
        UUID school = UUID.randomUUID();
        UUID recipient = UUID.randomUUID();
        UUID sender = UUID.randomUUID();
        var actor = new Caller(sender, "DIRECTOR", school.toString());
        String key = UUID.randomUUID().toString();
        org.mockito.Mockito.when(userClient.getUserForAuthorization(recipient))
                .thenReturn(Mono.just(new UserProfile(recipient, null, null, school.toString(), true)));

        var receipts = Mono.zip(
                broadcast.sendBroadcast(List.of(recipient, recipient), "general", "Notice", "Broadcast",
                        "normal", sender, "CUSTOM", actor, key, null, null).contextWrite(Context.of(RequestTenant.KEY, school)),
                broadcast.sendBroadcast(List.of(recipient), "general", "Notice", "Broadcast",
                        "normal", sender, "CUSTOM", actor, key, null, null).contextWrite(Context.of(RequestTenant.KEY, school))).block();

        assertThat(receipts.getT1().getId()).isNotNull().isEqualTo(receipts.getT2().getId());
        assertThat(receipts.getT1().getRecipientCount()).isEqualTo(1);
        assertThat(rowCount("broadcast_messages", school)).isEqualTo(2);
        assertThat(db.sql("SELECT status FROM broadcast_messages WHERE tenant_id = $1")
                .bind(0, school).map(row -> row.get(0, String.class)).all().collectList().block())
                .containsExactlyInAnyOrder("SENT", "REPLAYED");
        assertThat(rowCount("notification_inbox", school)).isEqualTo(1);
        assertThat(rowCount("notification_history", school)).isEqualTo(1);
    }

    @Test
    void failedBroadcastIsAuditedWithoutAnyDelivery() {
        UUID school = UUID.randomUUID();
        UUID recipient = UUID.randomUUID();
        UUID sender = UUID.randomUUID();
        org.mockito.Mockito.when(userClient.getUserForAuthorization(recipient)).thenReturn(Mono.empty());

        reactor.test.StepVerifier.create(broadcast.sendBroadcast(List.of(recipient), "general", null, "Notice",
                        null, sender, "CUSTOM", new Caller(sender, "SECRETARY", school.toString()), null, null, null)
                        .contextWrite(Context.of(RequestTenant.KEY, school)))
                .expectError(pe.edu.vallegrande.vgmsnotifications.domain.exception.BusinessException.class).verify();

        assertThat(rowCount("notification_inbox", school)).isZero();
        assertThat(db.sql("SELECT status, sender_role FROM broadcast_messages WHERE tenant_id = $1")
                .bind(0, school).map(row -> List.of(row.get("status", String.class), row.get("sender_role", String.class)))
                .one().block()).containsExactly("FAILED", "SECRETARY");
    }

    @Test
    void queueAndHistoryRequireTheTenantOfTheOriginalDelivery() {
        UUID school = UUID.randomUUID();
        UUID otherSchool = UUID.randomUUID();
        var request = new SendNotificationCommand(UUID.randomUUID(), null, "general", "Queued notice",
                "ambos", "normal", "Notice", null, UUID.randomUUID().toString());
        authorizeRecipient(request.getRecipientId(), school);
        authenticatedSend(request).contextWrite(Context.of(RequestTenant.KEY, school)).block();
        UUID queueId = db.sql("SELECT id FROM notification_queue WHERE tenant_id = $1")
                .bind(0, school).map(row -> row.get(0, UUID.class)).one().block();
        var queued = queueRepository.findPendingForRetry("PENDING", 500)
                .filter(item -> queueId.equals(item.getId())).single().block();

        queued.setTenantId(otherSchool);
        queued.markSent(java.time.LocalDateTime.now(java.time.ZoneId.of("America/Lima")));
        reactor.test.StepVerifier.create(queueRepository.save(queued)).expectError(IllegalStateException.class).verify();
        reactor.test.StepVerifier.create(historyRepository.updateStatusByTenantIdAndQueueId(
                otherSchool, queueId, "SENT", "DELIVERED", null)).expectError(IllegalStateException.class).verify();

        queued.setTenantId(school);
        assertThat(queueRepository.save(queued).block().getStatus()).isEqualTo("SENT");
        historyRepository.updateStatusByTenantIdAndQueueId(school, queueId, "SENT", "DELIVERED", null).block();
        assertThat(db.sql("SELECT status FROM notification_history WHERE tenant_id = $1 AND queue_id = $2")
                .bind(0, school).bind(1, queueId).map(row -> row.get(0, String.class)).one().block()).isEqualTo("SENT");
    }

    @Test
    void eventUpdateWithTheWrongTenantDoesNotChangeTheOriginalRow() {
        UUID school = UUID.randomUUID();
        var event = new NotificationEvent();
        event.setTenantId(school);
        event.setEventType("notice");
        event.setSourceService("qa");
        event.setPayload("{}");
        event.enqueue(3, java.time.LocalDateTime.now(java.time.ZoneId.of("America/Lima")));
        event.setCreatedAt(LocalDateTime.now(java.time.ZoneId.of("America/Lima")));
        var saved = eventRepository.save(event).block();

        saved.setTenantId(UUID.randomUUID());
        saved.markProcessed(java.time.LocalDateTime.now(java.time.ZoneId.of("America/Lima")));
        reactor.test.StepVerifier.create(eventRepository.save(saved)).expectError(IllegalStateException.class).verify();
        assertThat(eventRepository.findAllByTenantId(school).single().block().getStatus()).isEqualTo("PENDING");
        saved.setTenantId(school);
        assertThat(eventRepository.save(saved).block().getStatus()).isEqualTo("PROCESSED");
    }

    private long rowCount(String table, UUID school) {
        return db.sql("SELECT count(*) FROM " + table + " WHERE tenant_id = $1")
                .bind(0, school).map(row -> row.get(0, Long.class)).one().block();
    }

    @Test
    void absenceCreatesParentInboxPushQueueAndTeacherConversationWithoutDuplicates() {
        UUID school = UUID.randomUUID(), parent = UUID.randomUUID(), child = UUID.randomUUID(), teacher = UUID.randomUUID();
        org.mockito.Mockito.when(userClient.getUser(teacher)).thenReturn(reactor.core.publisher.Mono.just(
                new pe.edu.vallegrande.vgmsnotifications.domain.vo.UserProfile(teacher, "Ana", "Docente", school.toString(), true)));
        org.mockito.Mockito.when(userClient.getUserForAuthorization(child)).thenReturn(Mono.just(
                new UserProfile(child, "María", "Pérez", school.toString(), true)));
        org.mockito.Mockito.when(userClient.getUserForAuthorization(parent)).thenReturn(Mono.just(
                new UserProfile(parent, "Ana", "Pérez", school.toString(), true)));
        org.mockito.Mockito.when(userClient.getStudentGuardians(child)).thenReturn(Mono.just(List.of(parent)));
        var request = new SendNotificationCommand(parent, child, "falta", "Su hijo no asistió a clase.",
                "ambos", "normal", "Falta de María Pérez", teacher, "att-" + UUID.randomUUID());
        var receipt = authenticatedSend(request).contextWrite(Context.of(RequestTenant.KEY, school)).block();
        authenticatedSend(request).contextWrite(Context.of(RequestTenant.KEY, school)).block();
        var notice = getInbox.getInbox(parent, 20, 0).contextWrite(Context.of(RequestTenant.KEY, school))
                .filter(item -> receipt.getNotificationId().equals(item.getId())).single().block();
        assertThat(notice.getStudentId()).isEqualTo(child);
        assertThat(notice.getConversationId()).isNotNull();
        Long messages = db.sql("SELECT count(*) FROM conversation_messages WHERE conversation_id = $1 AND tenant_id = $2")
                .bind(0, notice.getConversationId()).bind(1, school).map(row -> row.get(0, Long.class)).one().block();
        assertThat(messages).isEqualTo(1L);
        Long queued = db.sql("SELECT count(*) FROM notification_queue WHERE recipient_id = $1 AND tenant_id = $2")
                .bind(0, parent).bind(1, school).map(row -> row.get(0, Long.class)).one().block();
        assertThat(queued).isEqualTo(1L);
    }

    @Test
    void aLateArrivalAppearsOnceForTheCorrectParentAndSchool() {
        UUID school = UUID.randomUUID();
        UUID otherSchool = UUID.randomUUID();
        UUID parent = UUID.randomUUID();
        authorizeRecipient(parent, school);
        String key = "attendance-" + UUID.randomUUID();
        var request = new SendNotificationCommand(parent, null, "tardanza",
                "Llegó tarde a clase.", "web", "normal", "Tardanza del estudiante", null, key);

        var first = authenticatedSend(request)
                .contextWrite(Context.of(RequestTenant.KEY, school)).block();
        assertThat(first).isNotNull();
        assertThat(first.getStatus()).isEqualTo("SENT");
        assertThat(first.getNotificationId()).isNotNull();

        var duplicate = authenticatedSend(request)
                .contextWrite(Context.of(RequestTenant.KEY, school)).block();
        assertThat(duplicate.getNotificationId()).isEqualTo(first.getNotificationId());

        var ownInbox = getInbox.getInbox(parent, 20, 0)
                .contextWrite(Context.of(RequestTenant.KEY, school)).collectList().block();
        assertThat(ownInbox).filteredOn(n -> first.getNotificationId().equals(n.getId()))
                .singleElement().satisfies(notice -> {
                    assertThat(notice.getNotificationType()).isEqualTo("tardanza");
                    assertThat(notice.getTitle()).isEqualTo("Tardanza del estudiante");
                    assertThat(notice.getBody()).isEqualTo("Llegó tarde a clase.");
                });

        var foreignInbox = getInbox.getInbox(parent, 20, 0)
                .contextWrite(Context.of(RequestTenant.KEY, otherSchool)).collectList().block();
        assertThat(foreignInbox).noneMatch(n -> first.getNotificationId().equals(n.getId()));
    }
    @Test
    void internalProducerWithoutTenantUsesTheRecipientsVerifiedInstitution() {
        UUID school = UUID.randomUUID(), parent = UUID.randomUUID();
        authorizeRecipient(parent, school);
        org.mockito.Mockito.when(userClient.getUser(parent)).thenReturn(reactor.core.publisher.Mono.just(
                new pe.edu.vallegrande.vgmsnotifications.domain.vo.UserProfile(parent, "Parent", "Fixture", school.toString(), true)));
        var request = new SendNotificationCommand(parent, null, "general", "Internal delivery", "web", "normal",
                "Verified institution", null, "internal-" + UUID.randomUUID());
        var first = authenticatedSend(request).block();
        var repeated = authenticatedSend(request).block();
        assertThat(repeated.getNotificationId()).isEqualTo(first.getNotificationId());
        var notices = getInbox.getInbox(parent, 20, 0)
                .contextWrite(Context.of(RequestTenant.KEY, school)).collectList().block();
        assertThat(notices).singleElement().satisfies(notice -> {
            assertThat(notice.getTenantId()).isEqualTo(school);
            assertThat(notice.getId()).isEqualTo(first.getNotificationId());
        });
    }
    private void authorizeRecipient(UUID recipient, UUID tenant) {
        org.mockito.Mockito.when(userClient.getUserForAuthorization(recipient))
                .thenReturn(Mono.just(new UserProfile(recipient, "Parent", "Fixture", tenant.toString(), true)));
    }

}
