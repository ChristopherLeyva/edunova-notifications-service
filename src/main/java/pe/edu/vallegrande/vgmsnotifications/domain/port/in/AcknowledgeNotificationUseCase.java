package pe.edu.vallegrande.vgmsnotifications.domain.port.in;

import pe.edu.vallegrande.vgmsnotifications.domain.model.NotificationReply;
import reactor.core.publisher.Flux;
import reactor.core.publisher.Mono;
import java.util.UUID;
import pe.edu.vallegrande.vgmsnotifications.domain.vo.ListWindow;

public interface AcknowledgeNotificationUseCase {
    Mono<Void> acknowledge(UUID notificationId, UUID userId);
    Mono<Void> respond(UUID notificationId, UUID userId, String responseType, String responseText);
    Mono<Boolean> isAcknowledged(UUID notificationId, UUID userId);
    /** Respuestas de una notificación en una ventana acotada (limit y offset). */
    Flux<NotificationReply> getResponses(UUID notificationId, ListWindow window);
    Mono<Long> getResponseCount(UUID notificationId);
}
