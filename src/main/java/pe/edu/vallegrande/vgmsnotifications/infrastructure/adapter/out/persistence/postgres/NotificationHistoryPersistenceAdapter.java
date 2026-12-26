package pe.edu.vallegrande.vgmsnotifications.infrastructure.adapter.out.persistence.postgres;

import pe.edu.vallegrande.vgmsnotifications.infrastructure.adapter.out.persistence.postgres.mapper.EntityMapper;

import pe.edu.vallegrande.vgmsnotifications.infrastructure.adapter.out.persistence.postgres.repository.*;
import pe.edu.vallegrande.vgmsnotifications.domain.model.NotificationHistory;
import pe.edu.vallegrande.vgmsnotifications.domain.port.out.NotificationHistoryRepositoryPort;
import io.r2dbc.spi.Row;
import org.springframework.r2dbc.core.DatabaseClient;
import org.springframework.stereotype.Component;
import reactor.core.publisher.Flux;
import reactor.core.publisher.Mono;

import java.time.LocalDateTime;
import java.util.UUID;

@Component
public class NotificationHistoryPersistenceAdapter implements NotificationHistoryRepositoryPort {

    private final NotificationHistoryRepository springDataRepo;
    private final DatabaseClient databaseClient;

    public NotificationHistoryPersistenceAdapter(NotificationHistoryRepository springDataRepo, DatabaseClient databaseClient) {
        this.springDataRepo = springDataRepo;
        this.databaseClient = databaseClient;
    }

    private static DatabaseClient.GenericExecuteSpec bindNullable(
            DatabaseClient.GenericExecuteSpec spec, String name, Object valueToBind, Class<?> valueType) {
        return valueToBind == null ? spec.bindNull(name, valueType) : spec.bind(name, valueToBind);
    }

    @Override
    public Mono<NotificationHistory> save(NotificationHistory history) {
        UUID id = history.getId() != null ? history.getId() : UUID.randomUUID();
        var spec = databaseClient.sql("""
                        INSERT INTO notification_history
                        (id, queue_id, recipient_id, sender_user_id, channel, notification_type, title, body,
                         status, channel_status, error_message, tenant_id, sent_at)
                        VALUES
                        (:id, :queueId, :recipientId, :senderUserId, :channel, :notificationType, :title, :body,
                         :status, :channelStatus, :errorMessage, :tenantId, :sentAt)
                        RETURNING *
                        """)
                .bind("id", id)
                .bind("recipientId", history.getRecipientId())
                .bind("channel", history.getChannel())
                .bind("title", history.getTitle())
                .bind("body", history.getBody())
                .bind("status", history.getStatus())
                .bind("sentAt", history.getSentAt());
        spec = bindNullable(spec, "senderUserId", history.getSenderUserId(), java.util.UUID.class);
        spec = bindNullable(spec, "notificationType", history.getNotificationType(), String.class);
        spec = bindNullable(spec, "tenantId", history.getTenantId(), java.util.UUID.class);
        spec = history.getQueueId() != null
                ? spec.bind("queueId", history.getQueueId())
                : spec.bindNull("queueId", UUID.class);
        spec = history.getChannelStatus() != null
                ? spec.bind("channelStatus", history.getChannelStatus())
                : spec.bindNull("channelStatus", String.class);
        spec = history.getErrorMessage() != null
                ? spec.bind("errorMessage", history.getErrorMessage())
                : spec.bindNull("errorMessage", String.class);
        return spec
                .map((row, meta) -> mapRow(row))
                .one();
    }

    @Override
    public Mono<Void> updateStatusByTenantIdAndQueueId(UUID tenantId, UUID queueId, String status, String channelStatus, String errorMessage) {
        var update = databaseClient.sql("""
                        UPDATE notification_history
                        SET status = :status, channel_status = :channelStatus, error_message = :errorMessage
                        WHERE tenant_id = :tenantId AND queue_id = :queueId AND is_canonical
                        """)
                .bind("tenantId", tenantId)
                .bind("queueId", queueId)
                .bind("status", status)
                .bind("channelStatus", channelStatus);
        update = errorMessage == null ? update.bindNull("errorMessage", String.class)
                : update.bind("errorMessage", errorMessage);
        return update.fetch().rowsUpdated().flatMap(rows -> rows == 1 ? Mono.empty()
                : Mono.error(new IllegalStateException("Notification history was not updated within its tenant")));
    }

    @Override
    public Flux<NotificationHistory> findAllTenantsForGlobalAdmin(int offset, int limit) {
        return springDataRepo.findAllTenantsForGlobalAdmin(offset, limit).map(EntityMapper::toDomain);
    }

    @Override
    public Mono<Long> countAllTenantsForGlobalAdmin() {
        return springDataRepo.count();
    }

    @Override
    public Flux<NotificationHistory> findByTenantIdPaginated(UUID tenantId, int offset, int limit) {
        return databaseClient.sql("SELECT * FROM notification_history WHERE tenant_id = $1 "
                        + "ORDER BY sent_at DESC LIMIT $2 OFFSET $3")
                .bind(0, tenantId).bind(1, limit).bind(2, offset)
                .map((row, meta) -> mapRow(row)).all();
    }

    @Override
    public Mono<Long> countByTenantId(UUID tenantId) {
        return databaseClient.sql("SELECT COUNT(*) FROM notification_history WHERE tenant_id = $1")
                .bind(0, tenantId)
                .map((row, meta) -> row.get(0, Long.class)).one();
    }

    // ── Tenant-aware methods ──────────────────────────────────────────────

    @Override
    public Flux<NotificationHistory> findByTenantIdAndRecipientIdPaginated(UUID tenantId, UUID recipientId, int offset, int limit) {
        return databaseClient.sql("SELECT * FROM notification_history WHERE tenant_id = $1 AND recipient_id = $2 ORDER BY sent_at DESC LIMIT $3 OFFSET $4")
                .bind(0, tenantId).bind(1, recipientId).bind(2, limit).bind(3, offset)
                .map((row, meta) -> mapRow(row)).all();
    }

    @Override
    public Mono<Long> countByTenantIdAndRecipientId(UUID tenantId, UUID recipientId) {
        return databaseClient.sql("SELECT COUNT(*) FROM notification_history WHERE tenant_id = $1 AND recipient_id = $2")
                .bind(0, tenantId).bind(1, recipientId)
                .map(row -> row.get(0, Long.class)).one();
    }

    @Override
    public Mono<Long> countByTenantIdAndDateRange(UUID tenantId, LocalDateTime from, LocalDateTime to) {
        return databaseClient.sql("SELECT COUNT(*) FROM notification_history WHERE tenant_id = $1 AND sent_at BETWEEN $2 AND $3")
                .bind(0, tenantId).bind(1, from).bind(2, to)
                .map(row -> row.get(0, Long.class)).one();
    }

    private NotificationHistory mapRow(Row row) {
        NotificationHistory history = new NotificationHistory();
        history.setId(row.get("id", UUID.class));
        history.setQueueId(row.get("queue_id", UUID.class));
        history.setRecipientId(row.get("recipient_id", UUID.class));
        history.setSenderUserId(row.get("sender_user_id", UUID.class));
        history.setChannel(row.get("channel", String.class));
        history.setNotificationType(row.get("notification_type", String.class));
        history.setTitle(row.get("title", String.class));
        history.setBody(row.get("body", String.class));
        history.restoreDelivery(row.get("status", String.class), row.get("channel_status", String.class),
                row.get("error_message", String.class), row.get("sent_at", LocalDateTime.class));
        history.setTenantId(row.get("tenant_id", UUID.class));
        return history;
    }
}
