package pe.edu.vallegrande.vgmsnotifications.application.usecase;

import pe.edu.vallegrande.vgmsnotifications.domain.vo.AuditOutcome;
import static pe.edu.vallegrande.vgmsnotifications.domain.model.NotificationDefaults.BUSINESS_ZONE;

import pe.edu.vallegrande.vgmsnotifications.domain.model.DeliveryStatus;
import pe.edu.vallegrande.vgmsnotifications.domain.model.NotificationQueue;
import pe.edu.vallegrande.vgmsnotifications.domain.port.out.NotificationHistoryRepositoryPort;
import pe.edu.vallegrande.vgmsnotifications.domain.port.out.NotificationQueueRepositoryPort;
import pe.edu.vallegrande.vgmsnotifications.domain.port.in.ProcessNotificationQueueUseCase;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import reactor.core.publisher.Mono;
import reactor.core.publisher.Flux;
import pe.edu.vallegrande.vgmsnotifications.domain.port.out.NotificationMetricsClientPort;

import java.time.Duration;
import java.time.LocalDateTime;
import java.util.concurrent.atomic.AtomicBoolean;

@Service
public class NotificationQueueService implements ProcessNotificationQueueUseCase {

    private static final Logger log = LoggerFactory.getLogger(NotificationQueueService.class);

    private final NotificationQueueRepositoryPort queueRepo;
    private final NotificationHistoryRepositoryPort historyRepo;
    private final NotificationMetricsClientPort metrics;
    private final org.springframework.transaction.reactive.TransactionalOperator transactions;
    private final AtomicBoolean processing = new AtomicBoolean(false);

    public NotificationQueueService(NotificationQueueRepositoryPort queueRepo,
                                      NotificationHistoryRepositoryPort historyRepo,
                                      NotificationMetricsClientPort metrics, org.springframework.transaction.ReactiveTransactionManager transactionManager) {
        this.queueRepo = queueRepo;
        this.historyRepo = historyRepo;
        this.metrics = metrics;
        this.transactions = org.springframework.transaction.reactive.TransactionalOperator.create(transactionManager);
    }

    private static final int BATCH_SIZE = 50;
    private static final int DELIVERY_CONCURRENCY = 5;
    private static final Duration CYCLE_TIMEOUT = Duration.ofSeconds(15);

    @Override
    public Mono<Void> processPendingQueue() {
        return Mono.defer(() -> {
            if (!processing.compareAndSet(false, true)) return Mono.empty();
            return Flux.defer(() -> queueRepo.findPendingForRetry(DeliveryStatus.PENDING.name(), BATCH_SIZE))
                    .collectList()
                    .doOnNext(items -> metrics.recordQueueDepth(items.size()))
                    .flatMapMany(Flux::fromIterable)
                    .flatMap(this::processItem, DELIVERY_CONCURRENCY)
                    .timeout(CYCLE_TIMEOUT)
                    .then()
                    .doOnError(error -> log.error("Queue processing failed errorType={}", error.getClass().getSimpleName()))
                    .doFinally(signal -> processing.set(false));
        });
    }

    @Override
    public Mono<Void> processItem(NotificationQueue item) {
        return Mono.deferContextual(context -> {
            String available = context.getOrDefault("correlationId", "");
            String correlation = available.matches(pe.edu.vallegrande.vgmsnotifications.domain.model.NotificationLimits.CORRELATION_ID_PATTERN)
                    ? available : item.getId().toString();
            java.util.UUID attemptId = java.util.UUID.randomUUID();
            var outcome = new java.util.concurrent.atomic.AtomicReference<>(AuditOutcome.CANCELLED);
            return Mono.defer(() -> markSent(item)).as(transactions::transactional)
                    .doOnSuccess(changed -> {
                        outcome.set(Boolean.TRUE.equals(changed) ? AuditOutcome.SUCCESS : AuditOutcome.SKIPPED);
                        if (Boolean.TRUE.equals(changed)) item.markSent(LocalDateTime.now(BUSINESS_ZONE));
                    }).then()
                    .doOnError(error -> outcome.set(AuditOutcome.FAILED))
                    .doFinally(signal -> log.info(
                            "Notification audit timestamp={} correlationId={} attemptId={} action=PROCESS_QUEUE actorType=SYSTEM actor=notification-queue-scheduler tenant={} queue={} outcome={} signal={} deliveryStatus={}",
                            java.time.Instant.now(), correlation, attemptId, item.getTenantId(), item.getId(),
                            outcome.get(), signal.name(), item.getStatus()));
        });
    }

    private Mono<Boolean> markSent(NotificationQueue item) {
        return queueRepo.markSentIfPending(item.getTenantId(), item.getId())
                .flatMap(changed -> changed ? historyRepo.updateStatusByTenantIdAndQueueId(
                        item.getTenantId(), item.getId(), DeliveryStatus.SENT.name(), pe.edu.vallegrande.vgmsnotifications.domain.model.NotificationHistory.IN_APP_CHANNEL_STATUS, null).thenReturn(true) : Mono.just(false));
    }
}
