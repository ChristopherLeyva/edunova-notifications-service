package pe.edu.vallegrande.vgmsnotifications.domain.port.in;

import pe.edu.vallegrande.vgmsnotifications.domain.model.NotificationEvent;
import reactor.core.publisher.Flux;
import reactor.core.publisher.Mono;

public interface ProcessNotificationEventUseCase {
    Mono<Void> processEvent(NotificationEvent event);
    default Mono<Void> ingestEvent(String eventType, String sourceService, pe.edu.vallegrande.vgmsnotifications.domain.model.command.EventPayload payload) {
        return ingestEvent(eventType, sourceService, payload, null);
    }
    Mono<Void> ingestEvent(String eventType, String sourceService, pe.edu.vallegrande.vgmsnotifications.domain.model.command.EventPayload payload, String ingestionKey);
    default Flux<NotificationEvent> listAuthorizedEvents() {
        return listAuthorizedEvents(pe.edu.vallegrande.vgmsnotifications.domain.vo.ListWindow.defaults());
    }
    Flux<NotificationEvent> listAuthorizedEvents(pe.edu.vallegrande.vgmsnotifications.domain.vo.ListWindow window);
}
