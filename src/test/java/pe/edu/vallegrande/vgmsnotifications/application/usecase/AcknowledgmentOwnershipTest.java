package pe.edu.vallegrande.vgmsnotifications.application.usecase;

import pe.edu.vallegrande.vgmsnotifications.domain.vo.FailureReason;
import pe.edu.vallegrande.vgmsnotifications.domain.exception.BusinessException;
import pe.edu.vallegrande.vgmsnotifications.domain.exception.NotificationNotFoundException;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

import java.util.UUID;
import org.junit.jupiter.api.Test;
import pe.edu.vallegrande.vgmsnotifications.domain.port.out.NotificationInboxRepositoryPort;
import pe.edu.vallegrande.vgmsnotifications.domain.port.out.NotificationResponseRepositoryPort;
import pe.edu.vallegrande.vgmsnotifications.domain.model.BusinessErrors;
import pe.edu.vallegrande.vgmsnotifications.domain.model.NotificationInbox;
import pe.edu.vallegrande.vgmsnotifications.domain.port.out.CallerClientPort;
import reactor.core.publisher.Mono;
import reactor.test.StepVerifier;

class AcknowledgmentOwnershipTest {
    private final UUID tenantId = UUID.randomUUID();
    private final pe.edu.vallegrande.vgmsnotifications.domain.port.out.TenantScopeClientPort scope =
            () -> Mono.just(java.util.Optional.of(tenantId));
    @Test
    void cannotAcknowledgeNotificationAddressedToAnotherParent() {
        var inbox = mock(NotificationInboxRepositoryPort.class);
        var responses = mock(NotificationResponseRepositoryPort.class);
        NotificationInbox notice = NotificationInbox.create(UUID.randomUUID(), null, null);
        UUID id = UUID.randomUUID();
        when(inbox.findById(id)).thenReturn(Mono.just(notice));
        StepVerifier.create(new NotificationAcknowledgmentService(inbox, responses, new BusinessErrors(), mock(CallerClientPort.class), scope)
                        .acknowledge(id, UUID.randomUUID()))
                .expectError(NotificationNotFoundException.class)
                .verify();
        verify(inbox, never()).save(any());
        verifyNoInteractions(responses);
    }

    @Test
    void duplicateResponseProducesTypedConflictWithoutSavingAgain() {
        var inbox = mock(NotificationInboxRepositoryPort.class);
        var responses = mock(NotificationResponseRepositoryPort.class);
        UUID userId = UUID.randomUUID();
        UUID id = UUID.randomUUID();
        NotificationInbox notice = NotificationInbox.create(userId, null, null);
        notice.setTenantId(tenantId);
        when(inbox.findById(id)).thenReturn(Mono.just(notice));
        when(responses.existsByTenantIdAndNotificationIdAndResponderUserId(tenantId, id, userId)).thenReturn(Mono.just(true));

        StepVerifier.create(new NotificationAcknowledgmentService(inbox, responses, new BusinessErrors(), mock(CallerClientPort.class), scope)
                        .respond(id, userId, "question", "Entendido"))
                .expectErrorMatches(error -> error instanceof BusinessException business
                        && business.reason() == FailureReason.CONFLICT)
                .verify();
        verify(responses, never()).save(any());
    }

    @Test
    void managerCannotReadAcknowledgmentStatsAcrossTenantBoundary() {
        var inbox = mock(NotificationInboxRepositoryPort.class);
        var responses = mock(NotificationResponseRepositoryPort.class);
        var caller = mock(CallerClientPort.class);
        UUID notificationId = UUID.randomUUID();
        NotificationInbox notice = NotificationInbox.create(java.util.UUID.randomUUID(), null, null);
        notice.setTenantId(UUID.randomUUID());
        when(inbox.findById(notificationId)).thenReturn(Mono.just(notice));
        when(caller.resolveWithTenant()).thenReturn(Mono.just(new CallerClientPort.Caller(
                UUID.randomUUID(), "DIRECTOR", UUID.randomUUID().toString())));

        StepVerifier.create(new NotificationAcknowledgmentService(inbox, responses,
                         new BusinessErrors(), caller, scope).getResponseCount(notificationId))
                .expectError(NotificationNotFoundException.class)
                .verify();
        verifyNoInteractions(responses);
    }

    @Test
    void adminReadsAcknowledgmentStatsWithinSelectedTenant() {
        var inbox = mock(NotificationInboxRepositoryPort.class);
        var responses = mock(NotificationResponseRepositoryPort.class);
        var caller = mock(CallerClientPort.class);
        UUID notificationId = UUID.randomUUID();
        NotificationInbox notice = NotificationInbox.create(java.util.UUID.randomUUID(), null, null);
        notice.setTenantId(tenantId);
        when(inbox.findById(notificationId)).thenReturn(Mono.just(notice));
        when(caller.resolveWithTenant()).thenReturn(Mono.just(new CallerClientPort.Caller(
                UUID.randomUUID(), "ADMIN", null)));
        when(responses.countByTenantIdAndNotificationId(tenantId, notificationId)).thenReturn(Mono.just(4L));

        StepVerifier.create(new NotificationAcknowledgmentService(inbox, responses,
                         new BusinessErrors(), caller, scope).getResponseCount(notificationId))
                .expectNext(4L)
                .verifyComplete();
    }
}
