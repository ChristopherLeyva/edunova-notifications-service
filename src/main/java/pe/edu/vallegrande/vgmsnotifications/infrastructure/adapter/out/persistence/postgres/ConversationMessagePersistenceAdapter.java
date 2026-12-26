package pe.edu.vallegrande.vgmsnotifications.infrastructure.adapter.out.persistence.postgres;

import pe.edu.vallegrande.vgmsnotifications.domain.vo.FailureReason;
import pe.edu.vallegrande.vgmsnotifications.domain.exception.BusinessException;

import pe.edu.vallegrande.vgmsnotifications.domain.port.out.ConversationMessageRepositoryPort;
import pe.edu.vallegrande.vgmsnotifications.domain.model.ConversationMessage;
import io.r2dbc.spi.Row;
import org.springframework.r2dbc.core.DatabaseClient;
import org.springframework.stereotype.Repository;
import reactor.core.publisher.Flux;
import reactor.core.publisher.Mono;
import java.util.UUID;
import pe.edu.vallegrande.vgmsnotifications.infrastructure.security.RequestTenant;

@Repository
public class ConversationMessagePersistenceAdapter implements ConversationMessageRepositoryPort {

    private final DatabaseClient db;

    public ConversationMessagePersistenceAdapter(DatabaseClient db) {
        this.db = db;
    }

    private static DatabaseClient.GenericExecuteSpec bindNullable(
            DatabaseClient.GenericExecuteSpec spec, int index, Object valueToBind, Class<?> valueType) {
        return valueToBind == null ? spec.bindNull(index, valueType) : spec.bind(index, valueToBind);
    }

    @Override
    public Mono<ConversationMessage> save(ConversationMessage message) {
        return RequestTenant.requireCurrentTenantId().flatMap(tenant -> {
            if (message.getTenantId() != null && !tenant.equals(message.getTenantId())) {
                return Mono.error(new pe.edu.vallegrande.vgmsnotifications.domain.exception.NotificationNotFoundException(
                        "Recurso no disponible"));
            }
            message.setTenantId(tenant);
            return persist(message, tenant);
        });
    }

    private Mono<ConversationMessage> persist(ConversationMessage message, UUID tenant) {
        if (message.getId() == null) {
            message.setId(UUID.randomUUID());
            if (message.getSource() == null) message.setSource("unknown");
            var spec = db.sql("INSERT INTO conversation_messages (id, conversation_id, sender_user_id, sender_name, body, is_read, tenant_id, created_at, created_by, updated_by, source) SELECT $1,$2,$3,$4,$5,$6,$7,$8,CAST($3 AS TEXT),CAST($3 AS TEXT),$9 WHERE EXISTS (SELECT 1 FROM conversations WHERE id=$2 AND tenant_id=$7 AND is_active=TRUE AND deleted_at IS NULL)")
                    .bind(0, message.getId()).bind(1, message.getConversationId())
                    .bind(2, message.getSenderUserId())
                    .bind(4, message.getBody()).bind(5, message.getIsRead() != null ? message.getIsRead() : false)
                    .bind(6, message.getTenantId())
                    .bind(7, message.getCreatedAt())
                    .bind(8, message.getSource());
            spec = bindNullable(spec, 3, message.getSenderName(), String.class);
            return spec.fetch().rowsUpdated().flatMap(rows -> rows == 1 ? Mono.just(message)
                    : Mono.error(new pe.edu.vallegrande.vgmsnotifications.domain.exception.NotificationNotFoundException(
                            "Conversación no disponible")));
        }
        var spec = db.sql("UPDATE conversation_messages SET body=$2,is_read=$3,read_at=$4,edited_at=$5,updated_at=CURRENT_TIMESTAMP,updated_by=COALESCE($6,updated_by) WHERE id=$1 AND conversation_id=$7 AND tenant_id=$8 AND deleted_at IS NULL AND EXISTS (SELECT 1 FROM conversations c WHERE c.id=$7 AND c.tenant_id=$8 AND c.is_active=TRUE AND c.deleted_at IS NULL)")
                .bind(0, message.getId()).bind(1, message.getBody())
                .bind(2, Boolean.TRUE.equals(message.getIsRead())).bind(6, message.getConversationId())
                .bind(7, message.getTenantId());
        spec = bindNullable(spec, 3, message.getReadAt(), java.time.LocalDateTime.class);
        spec = bindNullable(spec, 4, message.getEditedAt(), java.time.LocalDateTime.class);
        spec = bindNullable(spec, 5, message.getUpdatedBy(), String.class);
        return spec.fetch().rowsUpdated().flatMap(rows -> rows == 1 ? Mono.just(message)
                : Mono.error(new BusinessException(FailureReason.CONFLICT, "El mensaje ya no está disponible para editar")));
    }

    @Override
    public Mono<ConversationMessage> findById(UUID conversationId, UUID messageId) {
        return RequestTenant.requireCurrentTenantId().flatMap(tenant -> db.sql("SELECT * FROM conversation_messages WHERE conversation_id=$1 AND id=$2 AND tenant_id=$3 AND EXISTS (SELECT 1 FROM conversations c WHERE c.id=$1 AND c.tenant_id=$3)")
                .bind(0, conversationId).bind(1, messageId).bind(2, tenant).map((row, meta) -> mapRow(row)).one());
    }

    @Override
    public Mono<ConversationMessage> setDeleted(UUID conversationId, UUID messageId, UUID actorId, boolean deleted) {
        return RequestTenant.requireCurrentTenantId().flatMap(tenant -> db.sql("""
                UPDATE conversation_messages SET
                    deleted_at=CASE WHEN $3 THEN CURRENT_TIMESTAMP ELSE NULL END,
                    deleted_by=CASE WHEN $3 THEN $4 ELSE NULL END,
                    record_status=CASE WHEN $3 THEN 'I' ELSE 'A' END,
                    updated_at=CURRENT_TIMESTAMP,updated_by=CAST($4 AS TEXT)
                WHERE conversation_id=$1 AND id=$2 AND tenant_id=$5 AND EXISTS (SELECT 1 FROM conversations c WHERE c.id=$1 AND c.tenant_id=$5 AND c.is_active=TRUE AND c.deleted_at IS NULL) RETURNING *
                """).bind(0, conversationId).bind(1, messageId).bind(2, deleted).bind(3, actorId)
                .bind(4, tenant).map((row, meta) -> mapRow(row)).one());
    }

    @Override
    public Flux<ConversationMessage> findDeletedByConversationId(UUID conversationId) {
        return RequestTenant.requireCurrentTenantId().flatMapMany(tenant -> db.sql("SELECT * FROM conversation_messages WHERE conversation_id=$1 AND deleted_at IS NOT NULL AND tenant_id=$2 ORDER BY deleted_at DESC,id DESC")
                .bind(0, conversationId).bind(1, tenant).map((row, meta) -> mapRow(row)).all());
    }

    @Override
    public Flux<ConversationMessage> findByConversationId(UUID conversationId) {
        return RequestTenant.requireCurrentTenantId().flatMapMany(tenant -> db.sql("SELECT * FROM conversation_messages WHERE conversation_id = $1 AND deleted_at IS NULL AND EXISTS (SELECT 1 FROM conversations WHERE id=$1 AND is_active=TRUE AND deleted_at IS NULL) AND tenant_id=$2 ORDER BY created_at ASC,id ASC")
                .bind(0, conversationId).bind(1, tenant).map((row, meta) -> mapRow(row)).all());
    }

    @Override
    public Mono<Void> markAllAsRead(UUID conversationId, UUID userId) {
        return RequestTenant.requireCurrentTenantId().flatMap(tenant -> db.sql("UPDATE conversation_messages SET is_read = true, read_at = NOW(),updated_at=NOW(),updated_by=CAST($2 AS TEXT) WHERE conversation_id = $1 AND sender_user_id != $2 AND is_read = false AND deleted_at IS NULL AND tenant_id=$3 AND EXISTS (SELECT 1 FROM conversations c WHERE c.id=$1 AND c.tenant_id=$3 AND c.is_active=TRUE AND c.deleted_at IS NULL)")
                .bind(0, conversationId).bind(1, userId).bind(2, tenant).then());
    }

    private ConversationMessage mapRow(Row row) {
        ConversationMessage m = ConversationMessage.restore(row.get("id", UUID.class),
                row.get("conversation_id", UUID.class), row.get("sender_user_id", UUID.class),
                row.get("is_read", Boolean.class), row.get("read_at", java.time.LocalDateTime.class));
        m.setSenderName(row.get("sender_name", String.class));
        m.setBody(row.get("body", String.class));
        m.setTenantId(row.get("tenant_id", UUID.class));
        m.setCreatedAt(row.get("created_at", java.time.LocalDateTime.class));
        m.setEditedAt(row.get("edited_at", java.time.LocalDateTime.class));
        m.setDeletedAt(row.get("deleted_at", java.time.LocalDateTime.class));
        m.setDeletedBy(row.get("deleted_by", UUID.class));
        m.setUpdatedBy(row.get("updated_by", String.class));
        m.setSource(row.get("source", String.class));
        return m;
    }
}
