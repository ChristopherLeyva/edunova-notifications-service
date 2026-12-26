package pe.edu.vallegrande.vgmsnotifications.domain.port.in;

public interface ProcessNotificationQueueUseCase {
    reactor.core.publisher.Mono<Void> processPendingQueue();
    reactor.core.publisher.Mono<Void> processItem(pe.edu.vallegrande.vgmsnotifications.domain.model.NotificationQueue item);
}
