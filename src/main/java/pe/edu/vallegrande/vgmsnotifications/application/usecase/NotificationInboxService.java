package pe.edu.vallegrande.vgmsnotifications.application.usecase;

import pe.edu.vallegrande.vgmsnotifications.domain.vo.ListWindow;
import pe.edu.vallegrande.vgmsnotifications.domain.port.out.CallerClientPort;
import pe.edu.vallegrande.vgmsnotifications.domain.port.in.GetInboxUseCase;
import pe.edu.vallegrande.vgmsnotifications.domain.model.result.InboxCounts;
import pe.edu.vallegrande.vgmsnotifications.domain.port.out.NotificationInboxRepositoryPort;
import pe.edu.vallegrande.vgmsnotifications.domain.model.BusinessErrors;
import pe.edu.vallegrande.vgmsnotifications.domain.model.NotificationInbox;
import pe.edu.vallegrande.vgmsnotifications.domain.port.out.TenantScopeClientPort;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import reactor.core.publisher.Flux;
import reactor.core.publisher.Mono;

import java.util.UUID;

@Service
public class NotificationInboxService implements GetInboxUseCase {

    private final NotificationInboxRepositoryPort inboxRepo;
    private final BusinessErrors failures;
    private final TenantScopeClientPort tenantScope;
    private final CallerClientPort caller;

    public NotificationInboxService(NotificationInboxRepositoryPort inboxRepo, BusinessErrors failures,
                                    TenantScopeClientPort tenantScope, CallerClientPort caller) {
        this.inboxRepo = inboxRepo;
        this.failures = failures;
        this.tenantScope = tenantScope;
        this.caller = caller;
    }

    @Override
    public Flux<NotificationInbox> getInbox(UUID recipientUserId, Integer limit, Integer offset) {
        int pageSize = limit != null ? limit : ListWindow.DEFAULT_PAGE_SIZE;
        int pageOffset = offset != null ? offset : 0;
        return tenantScope.requireTenantId().flatMapMany(tenantId ->
                inboxRepo.findByTenantIdAndRecipientUserIdPaginated(tenantId, recipientUserId, pageSize, pageOffset));
    }

    @Override
    @Transactional
    public Mono<Integer> markAllRead(UUID userId) {
        return requireOwnInbox(userId).flatMap(tenantId ->
                inboxRepo.markAllAsReadByTenantIdAndUserId(tenantId, userId));
    }

    @Override
    @Transactional
    public Mono<NotificationInbox> markRead(UUID id, UUID recipientUserId) {
        return requireOwnInbox(recipientUserId).flatMap(tenantId ->
                inboxRepo.markAsReadByTenantIdAndRecipientId(tenantId, recipientUserId, id))
                .switchIfEmpty(Mono.error(failures.notFound("Notificación no encontrada")));
    }

    private Mono<UUID> requireOwnInbox(UUID requestedUserId) {
        return tenantScope.requireTenantId().flatMap(tenantId -> caller.requireAuthenticated()
                .filter(actor -> actor.userId().equals(requestedUserId))
                .switchIfEmpty(Mono.error(failures.forbidden("Solo puedes modificar tu propia bandeja")))
                .thenReturn(tenantId));
    }

    @Override
    public Mono<InboxCounts> countInbox(UUID recipientUserId) {
        return tenantScope.requireTenantId().flatMap(tenantId -> {
            Mono<Long> totalMono;
            Mono<Long> unreadMono;
            Mono<Long> readMono;

                totalMono = inboxRepo.countByTenantIdAndRecipient(tenantId, recipientUserId);
                unreadMono = inboxRepo.countUnreadByTenantIdAndRecipient(tenantId, recipientUserId);
                readMono = inboxRepo.countReadByTenantIdAndRecipient(tenantId, recipientUserId);

            return totalMono.zipWith(unreadMono).zipWith(readMono)
                    .map(tuple -> new InboxCounts(
                            tuple.getT1().getT1(),
                            tuple.getT1().getT2(),
                            tuple.getT2()));
        });
    }
}
