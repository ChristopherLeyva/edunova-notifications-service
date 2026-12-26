package pe.edu.vallegrande.vgmsnotifications.infrastructure.config;

import static pe.edu.vallegrande.vgmsnotifications.domain.model.NotificationDefaults.BUSINESS_ZONE;

import pe.edu.vallegrande.vgmsnotifications.domain.model.NotificationEvent;
import pe.edu.vallegrande.vgmsnotifications.domain.port.in.ProcessNotificationEventUseCase;
import pe.edu.vallegrande.vgmsnotifications.domain.port.out.NotificationEventRepositoryPort;
import java.time.LocalDateTime;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import reactor.core.publisher.Mono;
import static pe.edu.vallegrande.vgmsnotifications.infrastructure.exception.GlobalExceptionHandler.safeDiagnostic;

/**
 * Dispara el ciclo de reintentos de eventos. La periodicidad es una concernida de
 * infraestructura: el caso de uso solo sabe procesar un evento.
 */
@Component
@ConditionalOnProperty(name = "notifications.scheduling.enabled", havingValue = "true", matchIfMissing = true)
public class NotificationEventScheduler {

    private static final Logger log = LoggerFactory.getLogger(NotificationEventScheduler.class);
    /** Espera entre ciclos de reintento de eventos pendientes. */
    static final long POLL_DELAY_MS = 5000;
    private static final int MAX_CONCURRENT_EVENTS = 4;

    private final NotificationEventRepositoryPort eventRepo;
    private final ProcessNotificationEventUseCase useCase;

    public NotificationEventScheduler(NotificationEventRepositoryPort eventRepo,
                                      ProcessNotificationEventUseCase useCase) {
        this.eventRepo = eventRepo;
        this.useCase = useCase;
    }

    @Scheduled(fixedDelay = POLL_DELAY_MS)
    public Mono<Void> pollPendingEvents() {
        return reactor.core.publisher.Flux.defer(() -> eventRepo.findPendingForRetry(LocalDateTime.now(BUSINESS_ZONE)))
                .flatMap(this::process, MAX_CONCURRENT_EVENTS)
                .doOnComplete(() -> log.info("Ciclo de procesamiento de eventos completado"))
                .doOnError(error -> log.error("Event polling failed errorType={}", error.getClass().getSimpleName(), safeDiagnostic(error)))
                .then();
    }

    private Mono<Void> process(NotificationEvent event) {
        return useCase.processEvent(event);
    }
}
