package pe.edu.vallegrande.vgmsnotifications.infrastructure.adapter.out.persistence.postgres;

import static pe.edu.vallegrande.vgmsnotifications.domain.model.NotificationDefaults.DEFAULT_PRIORITY;

import pe.edu.vallegrande.vgmsnotifications.infrastructure.adapter.out.persistence.postgres.mapper.EntityMapper;

import pe.edu.vallegrande.vgmsnotifications.infrastructure.adapter.out.persistence.postgres.repository.*;
import pe.edu.vallegrande.vgmsnotifications.domain.port.out.NotificationInboxRepositoryPort;
import pe.edu.vallegrande.vgmsnotifications.domain.model.NotificationInbox;
import io.r2dbc.spi.Row;
import pe.edu.vallegrande.vgmsnotifications.infrastructure.security.RequestTenant;
import org.springframework.r2dbc.core.DatabaseClient;
import org.springframework.stereotype.Component;
import reactor.core.publisher.Flux;
import reactor.core.publisher.Mono;

import java.time.LocalDateTime;
import java.util.UUID;

@Component
public class NotificationInboxPersistenceAdapter implements NotificationInboxRepositoryPort {

    // Tags are projected from normalized rows; no repeated values are stored in the parent.
    private static final String SELECT_INBOX = """
            SELECT n.*, (SELECT array_agg(t.tag ORDER BY t.position) FROM notification_inbox_tags t
                WHERE t.notification_id=n.id AND t.tenant_id=n.tenant_id) AS tag_values
            FROM notification_inbox n
            """;
    private final NotificationInboxRepository repo;
    private final DatabaseClient databaseClient;

    public NotificationInboxPersistenceAdapter(NotificationInboxRepository repo, DatabaseClient databaseClient) {
        this.repo = repo;
        this.databaseClient = databaseClient;
    }

    @Override
    @org.springframework.transaction.annotation.Transactional
    public Mono<NotificationInbox> save(NotificationInbox inbox) {
        // La institución autorizada es la del contexto; el objeto no puede traer otra.
        return RequestTenant.requireCurrentTenantId()
                .flatMap(tenant -> {
                    if (inbox.getTenantId() != null && !tenant.equals(inbox.getTenantId())) {
                        return Mono.error(new pe.edu.vallegrande.vgmsnotifications.domain.exception.NotificationNotFoundException("Recurso no disponible"));
                    }
                    inbox.setTenantId(tenant);
                    return saveInternal(inbox);
                });
    }

    private Mono<NotificationInbox> saveInternal(NotificationInbox inbox) {
        return inbox.getId() == null ? insertInbox(inbox) : updateInbox(inbox);
    }

    private Mono<NotificationInbox> insertInbox(NotificationInbox inbox) {
        UUID id = UUID.randomUUID();
        DatabaseClient.GenericExecuteSpec spec = databaseClient.sql("""
                        INSERT INTO notification_inbox
                        (id, recipient_user_id, sender_user_id, student_id, notification_type, conversation_id, title, body, channel,
                         idempotency_key, category, sub_category, is_read, read_at, metadata,
                         type, priority, scheduled_at, summary, tenant_id, created_at)
                        VALUES
                        (:id, :recipientUserId, :senderUserId, :studentId, :notificationType, :conversationId, :title, :body, :channel,
                         :idempotencyKey, :category, :subCategory, :isRead, :readAt, CAST(:metadata AS JSONB),
                         :type, :priority, :scheduledAt, :summary, :tenantId, :createdAt)
                        RETURNING *
                        """)
                .bind("id", id)
                .bind("recipientUserId", inbox.getRecipientUserId())
                .bind("notificationType", inbox.getNotificationType())
                .bind("title", inbox.getTitle())
                .bind("body", inbox.getBody())
                .bind("channel", inbox.getChannel())
                .bind("idempotencyKey", inbox.getIdempotencyKey() == null ? "auto-" + id : inbox.getIdempotencyKey())
                .bind("category", inbox.getCategory())
                .bindNull("subCategory", String.class)
                .bind("isRead", inbox.getIsRead())
                .bindNull("readAt", LocalDateTime.class)
                .bind("metadata", inbox.getMetadata() == null ? "{}" : inbox.getMetadata())
                .bind("type", inbox.getType() == null ? "message" : inbox.getType())
                .bind("priority", inbox.getPriority() == null ? DEFAULT_PRIORITY : inbox.getPriority())
                .bind("createdAt", inbox.getCreatedAt());

        // Columnas opcionales: DatabaseClient.bind() rechaza null, asi que hay que
        // decidir bind o bindNull. Sin esto, cualquier aviso sin studentId -que es
        // el caso de un evento, porque un evento no tiene alumno- devolvia 500.
        spec = bindNullable(spec, "senderUserId", inbox.getSenderUserId(), UUID.class);
        spec = bindNullable(spec, "studentId", inbox.getStudentId(), UUID.class);
        spec = bindNullable(spec, "conversationId", inbox.getConversationId(), UUID.class);
        spec = bindNullable(spec, "scheduledAt", inbox.getScheduledAt(), LocalDateTime.class);
        spec = bindNullable(spec, "summary", inbox.getSummary(), String.class);
        spec = bindNullable(spec, "tenantId", inbox.getTenantId(), UUID.class);
        return spec.map((row, meta) -> mapRow(row)).one()
                .flatMap(saved -> insertTags(saved, inbox.getTags()).thenReturn(saved));
    }

    private Mono<NotificationInbox> updateInbox(NotificationInbox inbox) {
        // El UPDATE solo persistia is_read y read_at, asi que el acuse de recibo se
        // perdia en silencio. Ahora escribe tambien is_acknowledged y acknowledged_at.
        DatabaseClient.GenericExecuteSpec spec = databaseClient.sql("""
                        UPDATE notification_inbox
                        SET is_read = :isRead,
                            read_at = :readAt,
                            is_acknowledged = :isAcknowledged,
                            acknowledged_at = :acknowledgedAt
                        WHERE id = :id AND tenant_id = :tenantId AND recipient_user_id = :recipientUserId
                        RETURNING *
                        """)
                .bind("id", inbox.getId())
                .bind("recipientUserId", inbox.getRecipientUserId())
                .bind("isRead", inbox.getIsRead());

        spec = bindNullable(spec, "readAt", inbox.getReadAt(), LocalDateTime.class);
        spec = bindNullable(spec, "isAcknowledged", inbox.getIsAcknowledged(), Boolean.class);
        spec = bindNullable(spec, "acknowledgedAt", inbox.getAcknowledgedAt(), LocalDateTime.class);

        DatabaseClient.GenericExecuteSpec update = spec;
        return RequestTenant.requireCurrentTenantId().flatMap(tenant ->
                update.bind("tenantId", tenant).map((row, meta) -> mapRow(row)).one().flatMap(this::loadTags));
    }

    @Override
    public Mono<NotificationInbox> findById(UUID id) {
        return RequestTenant.requireCurrentTenantId()
                .flatMap(tenant -> repo.findByTenantIdAndId(tenant, id)).map(EntityMapper::toDomain).flatMap(this::loadTags);
    }

    @Override
    public Mono<NotificationInbox> findByIdempotencyKey(String idempotencyKey) {
        return RequestTenant.requireCurrentTenantId()
                .flatMap(tenant -> repo.findByTenantIdAndIdempotencyKey(tenant, idempotencyKey))
                .map(EntityMapper::toDomain).flatMap(this::loadTags);
    }

    @Override
    public Mono<Void> lockDeliveryKey(UUID tenantId, String key) {
        return databaseClient.sql("SELECT pg_advisory_xact_lock(hashtext(:tenant), hashtext(:key))")
                .bind("tenant", tenantId.toString()).bind("key", key)
                .map((row, metadata) -> true).one().then();
    }

    // ── Tenant-aware methods ──────────────────────────────────────────────

    @Override
    public Flux<NotificationInbox> findByTenantIdAndRecipientUserIdPaginated(UUID tenantId, UUID recipientUserId, int limit, long offset) {
        return databaseClient.sql(SELECT_INBOX + "WHERE n.tenant_id=$1 AND n.recipient_user_id=$2 ORDER BY n.created_at DESC LIMIT $3 OFFSET $4")
                .bind(0, tenantId).bind(1, recipientUserId).bind(2, limit).bind(3, offset)
                .map((row, meta) -> mapProjectedRow(row)).all();
    }

    @Override
    public Mono<Long> countByTenantId(UUID tenantId) {
        return databaseClient.sql("SELECT COUNT(*) FROM notification_inbox WHERE tenant_id = $1")
                .bind(0, tenantId)
                .map(row -> row.get(0, Long.class)).one();
    }

    @Override
    public Mono<Long> countUnreadByTenantId(UUID tenantId) {
        return databaseClient.sql("SELECT COUNT(*) FROM notification_inbox WHERE tenant_id = $1 AND is_read = false")
                .bind(0, tenantId)
                .map(row -> row.get(0, Long.class)).one();
    }

    @Override
    public Mono<Long> countReadByTenantIdAndDateRange(UUID tenantId, LocalDateTime from, LocalDateTime to) {
        return databaseClient.sql("SELECT COUNT(*) FROM notification_inbox WHERE tenant_id = $1 AND is_read = true AND created_at BETWEEN $2 AND $3")
                .bind(0, tenantId).bind(1, from).bind(2, to)
                .map(row -> row.get(0, Long.class)).one();
    }

    @Override
    public Mono<Long> countByTenantIdAndRecipient(UUID tenantId, UUID recipientUserId) {
        return databaseClient.sql("SELECT COUNT(*) FROM notification_inbox WHERE tenant_id = $1 AND recipient_user_id = $2")
                .bind(0, tenantId).bind(1, recipientUserId)
                .map(row -> row.get(0, Long.class)).one();
    }

    @Override
    public Mono<Long> countUnreadByTenantIdAndRecipient(UUID tenantId, UUID recipientUserId) {
        return databaseClient.sql("SELECT COUNT(*) FROM notification_inbox WHERE tenant_id = $1 AND recipient_user_id = $2 AND is_read = false")
                .bind(0, tenantId).bind(1, recipientUserId)
                .map(row -> row.get(0, Long.class)).one();
    }

    @Override
    public Mono<Long> countReadByTenantIdAndRecipient(UUID tenantId, UUID recipientUserId) {
        return databaseClient.sql("SELECT COUNT(*) FROM notification_inbox WHERE tenant_id = $1 AND recipient_user_id = $2 AND is_read = true")
                .bind(0, tenantId).bind(1, recipientUserId)
                .map(row -> row.get(0, Long.class)).one();
    }

    @Override
    public Mono<NotificationInbox> markAsReadByTenantIdAndRecipientId(UUID tenantId, UUID recipientUserId, UUID id) {
        return databaseClient.sql("""
                UPDATE notification_inbox
                SET is_read = TRUE, read_at = NOW(), updated_at = NOW()
                WHERE tenant_id = $1 AND recipient_user_id = $2 AND id = $3
                RETURNING *
                """)
                .bind(0, tenantId).bind(1, recipientUserId).bind(2, id)
                .map((row, metadata) -> mapRow(row)).one().flatMap(this::loadTags);
    }

    @Override
    public Mono<Integer> markAllAsReadByTenantIdAndUserId(UUID tenantId, UUID userId) {
        return databaseClient.sql("UPDATE notification_inbox SET is_read = true, read_at = NOW() WHERE tenant_id = $1 AND recipient_user_id = $2 AND is_read = false")
                .bind(0, tenantId).bind(1, userId)
                .fetch().rowsUpdated().map(Math::toIntExact);
    }

    private Mono<Void> insertTags(NotificationInbox inbox, String[] values) {
        if (values == null || values.length == 0) return Mono.empty();
        return Flux.range(0, values.length).concatMap(position -> {
            var spec = databaseClient.sql("""
                    INSERT INTO notification_inbox_tags(notification_id,tenant_id,position,tag)
                    VALUES(:notificationId,:tenantId,:position,:tag)
                    """).bind("notificationId", inbox.getId()).bind("tenantId", inbox.getTenantId()).bind("position", position);
            return bindNullable(spec, "tag", values[position], String.class).then();
        }).then(Mono.fromRunnable(() -> inbox.setTags(values.clone())));
    }

    private Mono<NotificationInbox> loadTags(NotificationInbox inbox) {
        if (inbox.getTenantId() == null) return Mono.just(inbox);
        return databaseClient.sql("SELECT tag FROM notification_inbox_tags WHERE notification_id=$1 AND tenant_id=$2 ORDER BY position")
                .bind(0, inbox.getId()).bind(1, inbox.getTenantId())
                .map(row -> java.util.Optional.ofNullable(row.get("tag", String.class))).all().collectList()
                .map(tags -> {
                    inbox.setTags(tags.isEmpty() ? null : tags.stream().map(value -> value.orElse(null)).toArray(String[]::new));
                    return inbox;
                });
    }

    private NotificationInbox mapProjectedRow(Row row) {
        NotificationInbox inbox = mapRow(row);
        inbox.setTags(row.get("tag_values", String[].class));
        return inbox;
    }

    /** Elige entre bind y bindNull segun haya valor. */
    private static DatabaseClient.GenericExecuteSpec bindNullable(
            DatabaseClient.GenericExecuteSpec spec, String name, Object valueToBind, Class<?> valueType) {
        return valueToBind == null ? spec.bindNull(name, valueType) : spec.bind(name, valueToBind);
    }

    private NotificationInbox mapRow(Row row) {
        NotificationInbox inbox = NotificationInbox.restore(row.get("id", UUID.class),
                row.get("recipient_user_id", UUID.class), row.get("is_read", Boolean.class),
                row.get("read_at", LocalDateTime.class), row.get("is_acknowledged", Boolean.class),
                row.get("acknowledged_at", LocalDateTime.class));
        inbox.setSenderUserId(row.get("sender_user_id", UUID.class));
        inbox.setStudentId(row.get("student_id", UUID.class));
        inbox.setNotificationType(row.get("notification_type", String.class));
        inbox.setConversationId(row.get("conversation_id", UUID.class));
        inbox.setTitle(row.get("title", String.class));
        inbox.setBody(row.get("body", String.class));
        inbox.setChannel(row.get("channel", String.class));
        inbox.setIdempotencyKey(row.get("idempotency_key", String.class));
        inbox.setCategory(row.get("category", String.class));
        inbox.setSubCategory(row.get("sub_category", String.class));
        inbox.setMetadata(row.get("metadata", String.class));
        inbox.setType(row.get("type", String.class));
        inbox.setPriority(row.get("priority", String.class));
        inbox.setScheduledAt(row.get("scheduled_at", LocalDateTime.class));
        inbox.setSummary(row.get("summary", String.class));
        inbox.setTenantId(row.get("tenant_id", UUID.class));
        inbox.setCreatedAt(row.get("created_at", LocalDateTime.class));
        return inbox;
    }
}
