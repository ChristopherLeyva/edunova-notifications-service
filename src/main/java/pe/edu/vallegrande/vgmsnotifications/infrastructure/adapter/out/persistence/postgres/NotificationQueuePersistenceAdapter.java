package pe.edu.vallegrande.vgmsnotifications.infrastructure.adapter.out.persistence.postgres;

import pe.edu.vallegrande.vgmsnotifications.infrastructure.adapter.out.persistence.postgres.mapper.EntityMapper;

import pe.edu.vallegrande.vgmsnotifications.infrastructure.adapter.out.persistence.postgres.repository.*;
import pe.edu.vallegrande.vgmsnotifications.domain.model.NotificationQueue;
import pe.edu.vallegrande.vgmsnotifications.domain.port.out.NotificationQueueRepositoryPort;
import io.r2dbc.spi.Row;
import org.springframework.r2dbc.core.DatabaseClient;
import org.springframework.stereotype.Component;
import reactor.core.publisher.Flux;
import reactor.core.publisher.Mono;

import java.time.LocalDateTime;
import java.util.UUID;

@Component
public class NotificationQueuePersistenceAdapter implements NotificationQueueRepositoryPort {

    private final NotificationQueueRepository springDataRepo;
    private final DatabaseClient databaseClient;

    public NotificationQueuePersistenceAdapter(NotificationQueueRepository springDataRepo, DatabaseClient databaseClient) {
        this.springDataRepo = springDataRepo;
        this.databaseClient = databaseClient;
    }

    private static DatabaseClient.GenericExecuteSpec bindNullable(
            DatabaseClient.GenericExecuteSpec spec, String name, Object valueToBind, Class<?> valueType) {
        return valueToBind == null ? spec.bindNull(name, valueType) : spec.bind(name, valueToBind);
    }

    @Override
    public Mono<NotificationQueue> save(NotificationQueue queue) {
        if (queue.getRenderedTitle() != null && queue.getRenderedTitle().length() > pe.edu.vallegrande.vgmsnotifications.domain.model.NotificationLimits.MAX_RENDERED_TITLE_LENGTH) {
            return Mono.error(new pe.edu.vallegrande.vgmsnotifications.domain.exception.InvalidNotificationException(
                    "El título no puede superar " + pe.edu.vallegrande.vgmsnotifications.domain.model.NotificationLimits.MAX_RENDERED_TITLE_LENGTH + " caracteres"));
        }
        UUID id = queue.getId() != null ? queue.getId() : UUID.randomUUID();
        var spec = databaseClient.sql("""
                        INSERT INTO notification_queue
                        (id, recipient_id, channel, notification_type, priority, status,
                         retry_count, max_retries, rendered_title, rendered_body, last_error, next_retry_at, tenant_id, created_at, updated_at)
                        VALUES
                        (:id, :recipientId, :channel, :notificationType,
                         :priority, :status, :retryCount, :maxRetries, :renderedTitle, :renderedBody, :lastError, :nextRetryAt, :tenantId, :createdAt, :updatedAt)
                        ON CONFLICT (id) DO UPDATE SET
                            status = EXCLUDED.status,
                            retry_count = EXCLUDED.retry_count,
                            last_error = EXCLUDED.last_error,
                            next_retry_at = EXCLUDED.next_retry_at,
                            updated_at = EXCLUDED.updated_at
                        WHERE notification_queue.tenant_id = EXCLUDED.tenant_id AND notification_queue.status = 'PENDING'
                        RETURNING *
                        """)
                .bind("id", id)
                .bind("recipientId", queue.getRecipientId())
                .bind("channel", queue.getChannel())
                .bind("notificationType", queue.getNotificationType())
                .bind("priority", queue.getPriority())
                .bind("status", queue.getStatus())
                .bind("retryCount", queue.getRetryCount())
                .bind("maxRetries", queue.getMaxRetries())
                .bind("lastError", queue.getLastError() != null ? queue.getLastError() : "")
                .bind("createdAt", queue.getCreatedAt())
                .bind("updatedAt", queue.getUpdatedAt());
        spec = queue.getNextRetryAt() != null
                ? spec.bind("nextRetryAt", queue.getNextRetryAt())
                : spec.bindNull("nextRetryAt", LocalDateTime.class);
        // tenant_id no estaba en el INSERT: la columna quedaba siempre NULL y el
        // indice por sede no servia para nada.
        spec = bindNullable(spec, "tenantId", queue.getTenantId(), java.util.UUID.class);
        spec = bindNullable(spec, "renderedTitle", queue.getRenderedTitle(), String.class);
        spec = bindNullable(spec, "renderedBody", queue.getRenderedBody(), String.class);
        return spec
                .map((row, meta) -> mapRow(row))
                .one()
                .switchIfEmpty(Mono.error(new IllegalStateException("Notification queue was not updated within its tenant")));
    }

    @Override
    public Mono<Boolean> markSentIfPending(UUID tenantId, UUID queueId) {
        return databaseClient.sql("""
                UPDATE notification_queue SET status='SENT', last_error=NULL, next_retry_at=NULL, updated_at=NOW()
                WHERE id=:id AND tenant_id=:tenantId AND status='PENDING'
                """).bind("id", queueId).bind("tenantId", tenantId)
                .fetch().rowsUpdated().map(rows -> rows == 1);
    }

    @Override
    public Flux<NotificationQueue> findPendingForRetry(String status, int limit) {
        return springDataRepo.findPendingForRetry(status, limit).map(EntityMapper::toDomain);
    }

    private NotificationQueue mapRow(Row row) {
        NotificationQueue queue = NotificationQueue.restore(row.get("id", UUID.class),
                row.get("recipient_id", UUID.class), row.get("channel", String.class),
                row.get("notification_type", String.class));
        queue.setPriority(row.get("priority", String.class));
        queue.restoreProgress(row.get("status", String.class), row.get("retry_count", Integer.class),
                row.get("max_retries", Integer.class), row.get("last_error", String.class),
                row.get("next_retry_at", LocalDateTime.class));
        queue.setRenderedTitle(row.get("rendered_title", String.class));
        queue.setRenderedBody(row.get("rendered_body", String.class));
        queue.setTenantId(row.get("tenant_id", UUID.class));
        queue.setCreatedAt(row.get("created_at", LocalDateTime.class));
        queue.setUpdatedAt(row.get("updated_at", LocalDateTime.class));
        return queue;
    }
}
