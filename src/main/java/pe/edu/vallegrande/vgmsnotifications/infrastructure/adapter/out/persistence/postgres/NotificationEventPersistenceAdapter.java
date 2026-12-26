package pe.edu.vallegrande.vgmsnotifications.infrastructure.adapter.out.persistence.postgres;

import pe.edu.vallegrande.vgmsnotifications.domain.vo.ListWindow;
import pe.edu.vallegrande.vgmsnotifications.domain.port.out.NotificationEventRepositoryPort;
import pe.edu.vallegrande.vgmsnotifications.domain.model.NotificationEvent;
import io.r2dbc.spi.Row;
import org.springframework.r2dbc.core.DatabaseClient;
import org.springframework.stereotype.Repository;
import reactor.core.publisher.Flux;
import reactor.core.publisher.Mono;
import java.time.LocalDateTime;
import java.util.UUID;

@Repository
public class NotificationEventPersistenceAdapter implements NotificationEventRepositoryPort {

    private final DatabaseClient db;

    public NotificationEventPersistenceAdapter(DatabaseClient db) {
        this.db = db;
    }

    private static DatabaseClient.GenericExecuteSpec bindNullable(
            DatabaseClient.GenericExecuteSpec spec, int index, Object valueToBind, Class<?> valueType) {
        return valueToBind == null ? spec.bindNull(index, valueType) : spec.bind(index, valueToBind);
    }

    @Override
    public Mono<NotificationEvent> save(NotificationEvent event) {
        if (event == null || event.getTenantId() == null || event.getTenantId().equals(new UUID(0, 0))) {
            return Mono.error(new IllegalArgumentException("A notification event requires a valid tenant"));
        }
        if (event.getId() == null) {
            event.setId(UUID.randomUUID());
            if (event.getIngestionKey() == null) event.setIngestionKey(event.getSourceService() + ":" + UUID.randomUUID());
            var spec = db.sql("INSERT INTO notification_events (id, event_type, source_service, payload, status, retry_count, max_retries, next_retry_at, tenant_id, created_at, ingestion_key) VALUES ($1,$2,$3,CAST($4 AS JSONB),$5,$6,$7,$8,$9,$10, $11) ON CONFLICT (tenant_id, ingestion_key) DO UPDATE SET ingestion_key=EXCLUDED.ingestion_key WHERE notification_events.event_type=EXCLUDED.event_type AND notification_events.source_service=EXCLUDED.source_service AND notification_events.payload=EXCLUDED.payload RETURNING *")
                    .bind(0, event.getId()).bind(1, event.getEventType())
                    .bind(2, event.getSourceService()).bind(3, event.getPayload())
                    .bind(4, event.getStatus()).bind(5, event.getRetryCount())
                    .bind(6, event.getMaxRetries()).bind(9, event.getCreatedAt());
            spec = bindNullable(spec, 7, event.getNextRetryAt(), LocalDateTime.class);
            spec = spec.bind(8, event.getTenantId()).bind(10, event.getIngestionKey());
            return spec.map((row, meta) -> mapRow(row)).one()
                    .switchIfEmpty(Mono.error(new pe.edu.vallegrande.vgmsnotifications.domain.exception.BusinessException(
                            pe.edu.vallegrande.vgmsnotifications.domain.vo.FailureReason.CONFLICT,
                            "La clave de ingestión ya se utilizó con otro contenido")));
        }
        var spec = db.sql("UPDATE notification_events SET status=$2, retry_count=$3, processed_at=$4, error_message=$5 WHERE id=$1 AND tenant_id=$6")
                .bind(0, event.getId()).bind(1, event.getStatus())
                .bind(2, event.getRetryCount());
        spec = spec.bind(5, event.getTenantId());
        spec = bindNullable(spec, 3, event.getProcessedAt(), LocalDateTime.class);
        spec = bindNullable(spec, 4, event.getErrorMessage(), String.class);
        return spec.fetch().rowsUpdated().flatMap(rows -> rows == 1
                ? Mono.just(event)
                : Mono.error(new IllegalStateException("Notification event was not updated within its tenant")));
    }

    @Override
    public Flux<NotificationEvent> findAllTenantsForGlobalAdmin() {
        return db.sql("SELECT * FROM notification_events ORDER BY created_at DESC LIMIT " + ListWindow.MAX_LIMIT)
                .map((row, meta) -> mapRow(row)).all();
    }

    @Override
    public Flux<NotificationEvent> findPendingForRetry(LocalDateTime now) {
        return db.sql("SELECT * FROM notification_events WHERE tenant_id IS NOT NULL AND status = 'PENDING' AND next_retry_at <= $1 ORDER BY created_at ASC LIMIT " + ListWindow.EVENT_BATCH_SIZE)
                .bind(0, now).map((row, meta) -> mapRow(row)).all();
    }

    // ── Tenant-aware methods ──────────────────────────────────────────────

    @Override
    public Flux<NotificationEvent> findAllByTenantId(UUID tenantId) {
        return db.sql("SELECT * FROM notification_events WHERE tenant_id = $1 ORDER BY created_at DESC LIMIT " + ListWindow.MAX_LIMIT)
                .bind(0, tenantId).map((row, meta) -> mapRow(row)).all();
    }

    @Override
    public Flux<NotificationEvent> findPendingForRetryByTenantId(UUID tenantId, LocalDateTime now) {
        return db.sql("SELECT * FROM notification_events WHERE tenant_id = $1 AND status = 'PENDING' AND next_retry_at <= $2 ORDER BY created_at ASC LIMIT " + ListWindow.EVENT_BATCH_SIZE)
                .bind(0, tenantId).bind(1, now).map((row, meta) -> mapRow(row)).all();
    }

    @Override
    public Mono<Long> countByTenantIdAndStatus(UUID tenantId, String status) {
        return db.sql("SELECT COUNT(*) FROM notification_events WHERE tenant_id = $1 AND status = $2")
                .bind(0, tenantId).bind(1, status).map(row -> row.get(0, Long.class)).one();
    }

    private NotificationEvent mapRow(Row row) {
        NotificationEvent e = new NotificationEvent();
        e.setId(row.get("id", UUID.class));
        e.setIngestionKey(row.get("ingestion_key", String.class));
        e.setEventType(row.get("event_type", String.class));
        e.setSourceService(row.get("source_service", String.class));
        e.setPayload(row.get("payload", String.class));
        e.restoreProgress(row.get("status", String.class), row.get("retry_count", Integer.class),
                row.get("max_retries", Integer.class), row.get("next_retry_at", java.time.LocalDateTime.class),
                row.get("processed_at", java.time.LocalDateTime.class), row.get("error_message", String.class));
        e.setTenantId(row.get("tenant_id", UUID.class));
        e.setCreatedAt(row.get("created_at", java.time.LocalDateTime.class));
        return e;
    }
}
