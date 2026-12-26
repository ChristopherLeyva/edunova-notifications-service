package pe.edu.vallegrande.vgmsnotifications.application.usecase;

import pe.edu.vallegrande.vgmsnotifications.domain.port.out.NotificationHistoryRepositoryPort;
import pe.edu.vallegrande.vgmsnotifications.domain.port.out.NotificationQueueRepositoryPort;
import pe.edu.vallegrande.vgmsnotifications.domain.model.NotificationQueue;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.mockito.quality.Strictness;
import org.mockito.junit.jupiter.MockitoSettings;
import reactor.core.publisher.Flux;
import reactor.core.publisher.Mono;

import java.util.UUID;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.mockingDetails;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
@MockitoSettings(strictness = Strictness.LENIENT)
class NotificationQueueServiceTest {

    @Mock
    private NotificationQueueRepositoryPort queueRepo;

    @Mock
    private NotificationHistoryRepositoryPort historyRepo;

    private NotificationQueueService processor;

    @BeforeEach
    void setUp() {
        org.mockito.Mockito.lenient().when(historyRepo.updateStatusByTenantIdAndQueueId(
                org.mockito.ArgumentMatchers.nullable(UUID.class), org.mockito.ArgumentMatchers.nullable(UUID.class),
                any(), any(), org.mockito.ArgumentMatchers.isNull())).thenReturn(Mono.empty());
        when(queueRepo.markSentIfPending(org.mockito.ArgumentMatchers.nullable(UUID.class), any()))
                .thenReturn(Mono.just(true));
        processor = new NotificationQueueService(queueRepo, historyRepo,
                org.mockito.Mockito.mock(pe.edu.vallegrande.vgmsnotifications.domain.port.out.NotificationMetricsClientPort.class), TestTransactions.manager());
    }

    @Test
    void shouldProcessPendingItems() {
        NotificationQueue item = new NotificationQueue(UUID.randomUUID(), "web", "falta", "normal", "falta", "Su hijo ha falta hoy");
        item.setTenantId(UUID.randomUUID());
        when(queueRepo.findPendingForRetry("PENDING", 50)).thenReturn(Flux.just(item));

        reactor.test.StepVerifier.create(processor.processPendingQueue()).verifyComplete();

        verify(queueRepo).findPendingForRetry("PENDING", 50);
    }

    @Test
    void legacyExternalChannelCompletesAsInAppDelivery() {
        NotificationQueue item = new NotificationQueue(UUID.randomUUID(), "externo", "falta", "normal", "falta", "Su hijo ha falta hoy");
        item.setTenantId(UUID.randomUUID());
        when(queueRepo.findPendingForRetry("PENDING", 50)).thenReturn(Flux.just(item));

        reactor.test.StepVerifier.create(processor.processPendingQueue()).verifyComplete();

        verify(historyRepo).updateStatusByTenantIdAndQueueId(
                item.getTenantId(), item.getId(), "SENT", "IN_APP", null);
    }

    @Test
    void shouldDoNothingWhenQueueEmpty() {
        when(queueRepo.findPendingForRetry("PENDING", 50)).thenReturn(Flux.empty());

        reactor.test.StepVerifier.create(processor.processPendingQueue()).verifyComplete();

        verify(queueRepo).findPendingForRetry("PENDING", 50);
        verify(queueRepo, never()).save(any());
    }

    @Test
    @DisplayName("un fallo reactivo libera el flag y el ciclo siguiente vuelve a procesar")
    void reactiveFailureReleasesTheProcessingFlag() throws InterruptedException {
        when(queueRepo.findPendingForRetry("PENDING", 50))
                .thenAnswer(inv -> Flux.error(new IllegalStateException("notifications caido")));

        reactor.test.StepVerifier.create(processor.processPendingQueue()).expectError(IllegalStateException.class).verify();
        reactor.test.StepVerifier.create(processor.processPendingQueue()).expectError(IllegalStateException.class).verify();

        verify(queueRepo, times(2)).findPendingForRetry("PENDING", 50);
    }
    @Test
    void confirmedOrUnavailableWorkDoesNotRepeatTheHistoryWrite() {
        var item = new NotificationQueue(UUID.randomUUID(), "web", "general", "normal", "Title", "Body");
        item.setTenantId(UUID.randomUUID());
        when(queueRepo.markSentIfPending(item.getTenantId(), item.getId())).thenReturn(Mono.just(false));
        reactor.test.StepVerifier.create(processor.processItem(item)).verifyComplete();
        org.mockito.Mockito.verifyNoInteractions(historyRepo);
    }

}
