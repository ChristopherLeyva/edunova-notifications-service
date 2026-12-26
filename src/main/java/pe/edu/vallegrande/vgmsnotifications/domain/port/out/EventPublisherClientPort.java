package pe.edu.vallegrande.vgmsnotifications.domain.port.out;

import java.util.UUID;
import reactor.core.publisher.Mono;

public interface EventPublisherClientPort {
    Mono<Void> requirePublisher(String sourceService, UUID tenantId);
}
