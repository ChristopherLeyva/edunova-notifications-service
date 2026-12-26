package pe.edu.vallegrande.vgmsnotifications.domain.port.out;

import pe.edu.vallegrande.vgmsnotifications.domain.model.BroadcastMessage;
import reactor.core.publisher.Mono;

import java.util.UUID;

public interface BroadcastMessageRepositoryPort {
    Mono<BroadcastMessage> save(BroadcastMessage message);
    Mono<BroadcastMessage> findByDeliveryKey(UUID tenantId, UUID senderUserId, String key);
}
