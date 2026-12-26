package pe.edu.vallegrande.vgmsnotifications.infrastructure.adapter.out.persistence.postgres;

import pe.edu.vallegrande.vgmsnotifications.infrastructure.adapter.out.persistence.postgres.mapper.EntityMapper;

import pe.edu.vallegrande.vgmsnotifications.infrastructure.adapter.out.persistence.postgres.repository.*;
import pe.edu.vallegrande.vgmsnotifications.domain.port.out.BroadcastMessageRepositoryPort;
import pe.edu.vallegrande.vgmsnotifications.domain.model.BroadcastMessage;
import org.springframework.stereotype.Component;
import reactor.core.publisher.Mono;

import java.util.UUID;

@Component
public class BroadcastMessagePersistenceAdapter implements BroadcastMessageRepositoryPort {

    private final NotificationBroadcastMessageRepository repo;

    public BroadcastMessagePersistenceAdapter(NotificationBroadcastMessageRepository repo) {
        this.repo = repo;
    }

    @Override
    public Mono<BroadcastMessage> save(BroadcastMessage message) {
        if (message.getSenderRole() == null || message.getSenderRole().isBlank() || message.getSenderRole().length() > BroadcastMessage.MAX_SENDER_ROLE_LENGTH) {
            return Mono.error(new pe.edu.vallegrande.vgmsnotifications.domain.exception.InvalidNotificationException(
                    "El rol del remitente es obligatorio y no puede superar "
                    + BroadcastMessage.MAX_SENDER_ROLE_LENGTH + " caracteres"));
        }
        return repo.save(EntityMapper.toEntity(message)).map(EntityMapper::toDomain);
    }

    @Override
    public Mono<BroadcastMessage> findByDeliveryKey(UUID tenantId, UUID senderUserId, String key) {
        return repo.findByTenantIdAndSenderUserIdAndIdempotencyKey(tenantId, senderUserId, key).map(EntityMapper::toDomain);
    }
}
