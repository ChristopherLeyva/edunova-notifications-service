package pe.edu.vallegrande.vgmsnotifications.application.usecase;

import static org.mockito.Mockito.*;
import static org.assertj.core.api.Assertions.assertThat;
import ch.qos.logback.classic.Logger;
import ch.qos.logback.core.read.ListAppender;
import org.slf4j.LoggerFactory;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import java.time.Instant;
import java.util.UUID;
import pe.edu.vallegrande.vgmsnotifications.domain.model.NotificationQueue;
import pe.edu.vallegrande.vgmsnotifications.domain.port.out.*;
import reactor.core.publisher.Flux;
import reactor.core.publisher.Mono;

class NotificationQueueAuditTest {
    @ParameterizedTest @ValueSource(booleans = {false, true})
    void recordsTimestampCorrelationSystemActorAndOutcomeWithoutPayload(boolean fail) {
        var queue = mock(NotificationQueueRepositoryPort.class);
        var history = mock(NotificationHistoryRepositoryPort.class);
        var item = new NotificationQueue(UUID.randomUUID(), "web", "general", "normal", "Private title", "Private message");
        item.setTenantId(UUID.randomUUID());
        when(queue.findPendingForRetry("PENDING", 50)).thenReturn(Flux.just(item));
        when(queue.markSentIfPending(any(), any())).thenReturn(fail ? Mono.error(new IllegalStateException("PRIVATE_FAILURE")) : Mono.just(true));
        when(history.updateStatusByTenantIdAndQueueId(any(), any(), any(), any(), isNull())).thenReturn(Mono.empty());
        var logger = (Logger) LoggerFactory.getLogger(NotificationQueueService.class);
        var appender = new ListAppender<ch.qos.logback.classic.spi.ILoggingEvent>();
        appender.start();logger.addAppender(appender);
        try {
            new NotificationQueueService(queue, history, mock(NotificationMetricsClientPort.class), TestTransactions.manager()).processPendingQueue().onErrorComplete().block();
            var entries = appender.list.stream().map(event -> event.getFormattedMessage())
                    .filter(message -> message.startsWith("Notification audit ")).toList();
            assertThat(entries).hasSize(1);
            String message = entries.getFirst();
            assertThat(message).contains("actorType=SYSTEM actor=notification-queue-scheduler", "correlationId=" + item.getId(),
                    "tenant=" + item.getTenantId(), "queue=" + item.getId(), "outcome=" + (fail ? "FAILED" : "SUCCESS"));
            Instant.parse(message.substring(message.indexOf("timestamp=") + 10, message.indexOf(" correlationId=")));
            assertThat(message).doesNotContain("Private title", "Private message", "PRIVATE_FAILURE");
        } finally {logger.detachAppender(appender);appender.stop();}
    }
}
