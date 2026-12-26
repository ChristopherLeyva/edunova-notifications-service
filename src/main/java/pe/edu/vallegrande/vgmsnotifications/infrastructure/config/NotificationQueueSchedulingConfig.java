package pe.edu.vallegrande.vgmsnotifications.infrastructure.config;

import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import pe.edu.vallegrande.vgmsnotifications.domain.port.in.ProcessNotificationQueueUseCase;

/** Timer configuration delegates all retry and delivery rules to the use case. */
@Component
@ConditionalOnProperty(name = "notifications.scheduling.enabled", havingValue = "true", matchIfMissing = true)
public class NotificationQueueSchedulingConfig {
    private final ProcessNotificationQueueUseCase useCase;

    public NotificationQueueSchedulingConfig(ProcessNotificationQueueUseCase useCase) {
        this.useCase = useCase;
    }

    @Scheduled(fixedDelayString = "${queue.processor.interval:30000}")
    public reactor.core.publisher.Mono<Void> processPendingQueue() {
        return reactor.core.publisher.Mono.defer(useCase::processPendingQueue);
    }
}
