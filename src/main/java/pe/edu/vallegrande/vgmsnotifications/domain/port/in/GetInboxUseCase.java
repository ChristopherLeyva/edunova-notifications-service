package pe.edu.vallegrande.vgmsnotifications.domain.port.in;

import pe.edu.vallegrande.vgmsnotifications.domain.model.result.InboxCounts;
import pe.edu.vallegrande.vgmsnotifications.domain.model.NotificationInbox;
import reactor.core.publisher.Flux;
import reactor.core.publisher.Mono;

import java.util.UUID;

public interface GetInboxUseCase {
    Flux<NotificationInbox> getInbox(UUID recipientUserId, Integer limit, Integer offset);
    Mono<NotificationInbox> markRead(UUID id, UUID recipientUserId);
    Mono<Integer> markAllRead(UUID userId);
    Mono<InboxCounts> countInbox(UUID recipientUserId);
}
