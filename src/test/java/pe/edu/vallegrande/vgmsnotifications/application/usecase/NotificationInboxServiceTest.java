package pe.edu.vallegrande.vgmsnotifications.application.usecase;

import pe.edu.vallegrande.vgmsnotifications.domain.port.out.NotificationInboxRepositoryPort;
import pe.edu.vallegrande.vgmsnotifications.domain.exception.NotificationNotFoundException;
import pe.edu.vallegrande.vgmsnotifications.domain.model.BusinessErrors;
import pe.edu.vallegrande.vgmsnotifications.domain.model.NotificationInbox;
import pe.edu.vallegrande.vgmsnotifications.domain.port.out.CallerClientPort;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import reactor.core.publisher.Flux;
import reactor.core.publisher.Mono;
import reactor.test.StepVerifier;

import java.time.LocalDateTime;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class NotificationInboxServiceTest {

    @Mock
    private NotificationInboxRepositoryPort inboxRepo;

    @Mock private CallerClientPort caller;

    private NotificationInboxService inboxService;
    private final UUID userId = UUID.randomUUID();
    private final UUID inboxId = UUID.randomUUID();
    private final UUID tenantId = UUID.randomUUID();

    @BeforeEach
    void setUp() {
        inboxService = new NotificationInboxService(inboxRepo, new BusinessErrors(),
                () -> Mono.just(java.util.Optional.of(tenantId)), caller);
        org.mockito.Mockito.lenient().when(caller.requireAuthenticated())
                .thenReturn(Mono.just(new CallerClientPort.Caller(userId, "PARENT", tenantId.toString())));
    }

    @Test
    void shouldReturnInboxPaginated() {
        NotificationInbox n1 = createInbox(UUID.randomUUID());
        NotificationInbox n2 = createInbox(UUID.randomUUID());

        when(inboxRepo.findByTenantIdAndRecipientUserIdPaginated(tenantId, userId, 20, 0))
                .thenReturn(Flux.just(n1, n2));

        StepVerifier.create(inboxService.getInbox(userId, null, null))
                .expectNext(n1, n2)
                .verifyComplete();
    }

    @Test
    void shouldUseCustomPaginationParams() {
        NotificationInbox n1 = createInbox(UUID.randomUUID());

        when(inboxRepo.findByTenantIdAndRecipientUserIdPaginated(tenantId, userId, 10, 30))
                .thenReturn(Flux.just(n1));

        StepVerifier.create(inboxService.getInbox(userId, 10, 30))
                .expectNext(n1)
                .verifyComplete();
    }

    @Test
    void shouldReturnEmptyWhenNoInboxEntries() {
        when(inboxRepo.findByTenantIdAndRecipientUserIdPaginated(tenantId, userId, 20, 0))
                .thenReturn(Flux.empty());

        StepVerifier.create(inboxService.getInbox(userId, null, null))
                .verifyComplete();
    }

    @Test
    void evenAnAdminCannotMarkAnotherUsersInboxRead() {
        when(caller.requireAuthenticated()).thenReturn(Mono.just(
                new CallerClientPort.Caller(UUID.randomUUID(), "ADMIN", tenantId.toString())));
        StepVerifier.create(inboxService.markAllRead(userId)).expectError(RuntimeException.class).verify();
        StepVerifier.create(inboxService.markRead(inboxId, userId)).expectError(RuntimeException.class).verify();
        org.mockito.Mockito.verifyNoInteractions(inboxRepo);
    }

    @Test
    void shouldMarkAllAsRead() {
        when(inboxRepo.markAllAsReadByTenantIdAndUserId(tenantId, userId)).thenReturn(Mono.just(3));

        StepVerifier.create(inboxService.markAllRead(userId))
                .assertNext(count -> assertEquals(3, count))
                .verifyComplete();
    }

    @Test
    void shouldMarkSingleAsRead() {
        NotificationInbox inbox = createInbox(inboxId);

        inbox.markRead();
        when(inboxRepo.markAsReadByTenantIdAndRecipientId(tenantId, userId, inboxId)).thenReturn(Mono.just(inbox));

        StepVerifier.create(inboxService.markRead(inboxId, userId))
                .assertNext(updated -> {
                    assertEquals(inboxId, updated.getId());
                    assertTrue(updated.getIsRead());
                    assertNotNull(updated.getReadAt());
                })
                .verifyComplete();
    }

    @Test
    void shouldErrorWhenInboxEntryNotFound() {
        when(inboxRepo.markAsReadByTenantIdAndRecipientId(tenantId, userId, inboxId)).thenReturn(Mono.empty());

        StepVerifier.create(inboxService.markRead(inboxId, userId))
                .expectError(NotificationNotFoundException.class)
                .verify();
    }

    private NotificationInbox createInbox(UUID id) {
        NotificationInbox n = NotificationInbox.create(userId, null, null);
        n.setId(id);
        n.setTenantId(tenantId);
        n.setSenderUserId(userId);
        n.setNotificationType("falta");
        n.setTitle("Test");
        n.setBody("Body");
        n.setChannel("web");
        n.setCreatedAt(LocalDateTime.now(java.time.ZoneId.of("America/Lima")));
        return n;
    }
}
