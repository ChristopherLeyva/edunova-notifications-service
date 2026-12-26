package pe.edu.vallegrande.vgmsnotifications.infrastructure.adapter.out.persistence.postgres;

import static pe.edu.vallegrande.vgmsnotifications.domain.model.NotificationDefaults.BUSINESS_ZONE;

import pe.edu.vallegrande.vgmsnotifications.domain.vo.FailureReason;
import pe.edu.vallegrande.vgmsnotifications.domain.exception.BusinessException;
import pe.edu.vallegrande.vgmsnotifications.domain.port.out.ConversationRepositoryPort;
import pe.edu.vallegrande.vgmsnotifications.domain.model.Conversation;
import pe.edu.vallegrande.vgmsnotifications.infrastructure.security.RequestTenant;
import io.r2dbc.spi.Row;
import org.springframework.r2dbc.core.DatabaseClient;
import org.springframework.stereotype.Repository;
import org.springframework.transaction.annotation.Transactional;
import reactor.core.publisher.Flux;
import reactor.core.publisher.Mono;
import java.time.LocalDateTime;
import java.util.List;
import java.util.UUID;

@Repository
public class ConversationPersistenceAdapter implements ConversationRepositoryPort {
    // This is a read projection, not an array column: members are stored as rows.
    private static final String SELECT = """
            SELECT c.*, ARRAY(SELECT p.participant_user_id FROM conversation_participants p
                WHERE p.conversation_id=c.id AND p.tenant_id=c.tenant_id ORDER BY p.position) AS participant_ids
            FROM conversations c
            """;
    private final DatabaseClient db;

    public ConversationPersistenceAdapter(DatabaseClient db) { this.db = db; }

    private static DatabaseClient.GenericExecuteSpec bindNullable(
            DatabaseClient.GenericExecuteSpec spec, int index, Object value, Class<?> type) {
        return value == null ? spec.bindNull(index, type) : spec.bind(index, value);
    }

    @Override
    @Transactional
    public Mono<Conversation> save(Conversation conversation) {
        return RequestTenant.requireCurrentTenantId().flatMap(tenant -> {
            if (conversation.getTenantId() != null && !tenant.equals(conversation.getTenantId())) {
                return Mono.error(new pe.edu.vallegrande.vgmsnotifications.domain.exception.NotificationNotFoundException("Recurso no disponible"));
            }
            conversation.setTenantId(tenant);
            return persist(conversation, tenant).flatMap(saved -> replaceParticipants(saved).thenReturn(saved));
        });
    }

    private Mono<Conversation> persist(Conversation conversation, UUID tenant) {
        LocalDateTime now = LocalDateTime.now(BUSINESS_ZONE);
        if (conversation.getId() == null) {
            conversation.setId(UUID.randomUUID());
            if (conversation.getCreatedAt() == null) conversation.setCreatedAt(now);
            if (conversation.getUpdatedAt() == null) conversation.setUpdatedAt(now);
            return insert(conversation, tenant);
        }
        if (conversation.getUpdatedAt() == null) conversation.setUpdatedAt(now);
        var spec = db.sql("""
                UPDATE conversations SET title=$2,type=$3,last_message_preview=$4,message_count=$5,
                    is_active=$6,is_pinned=$7,updated_at=$8,last_message_at=$9,updated_by=COALESCE($10,updated_by)
                WHERE id=$1 AND tenant_id=$11 AND is_active=TRUE AND deleted_at IS NULL
                """).bind(0, conversation.getId()).bind(1, conversation.getTitle()).bind(2, conversation.getType())
                .bind(3, conversation.getLastMessagePreview() == null ? "" : conversation.getLastMessagePreview())
                .bind(4, conversation.getMessageCount() == null ? 0 : conversation.getMessageCount())
                .bind(5, conversation.getIsActive() == null || conversation.getIsActive())
                .bind(6, Boolean.TRUE.equals(conversation.getIsPinned())).bind(7, conversation.getUpdatedAt());
        spec = bindNullable(spec, 8, conversation.getLastMessageAt(), LocalDateTime.class);
        spec = bindNullable(spec, 9, conversation.getUpdatedBy(), String.class).bind(10, tenant);
        return spec.fetch().rowsUpdated().flatMap(rows -> rows == 1 ? Mono.just(conversation)
                : Mono.error(new BusinessException(FailureReason.CONFLICT, "La conversación ya no está activa")));
    }

    private Mono<Conversation> insert(Conversation conversation, UUID tenant) {
        return db.sql("""
                    INSERT INTO conversations(id,title,type,created_by,last_message_preview,message_count,
                        is_active,is_pinned,tenant_id,created_at,updated_at)
                    VALUES($1,$2,$3,$4,$5,$6,$7,$8,$9,$10,$11)
                    """).bind(0, conversation.getId()).bind(1, conversation.getTitle())
                    .bind(2, conversation.getType()).bind(3, conversation.getCreatedBy())
                    .bind(4, conversation.getLastMessagePreview() == null ? "" : conversation.getLastMessagePreview())
                    .bind(5, conversation.getMessageCount() == null ? 0 : conversation.getMessageCount())
                    .bind(6, conversation.getIsActive() == null || conversation.getIsActive())
                    .bind(7, Boolean.TRUE.equals(conversation.getIsPinned())).bind(8, tenant)
                    .bind(9, conversation.getCreatedAt()).bind(10, conversation.getUpdatedAt()).then().thenReturn(conversation);
    }

    @Override
    @Transactional
    public Mono<Conversation> createIfAbsent(UUID creationId, Conversation conversation) {
        return RequestTenant.requireCurrentTenantId()
                .filter(tenant -> tenant.equals(conversation.getTenantId()))
                .switchIfEmpty(Mono.error(new BusinessException(FailureReason.ACCESS_DENIED, "La sede no coincide")))
                .flatMap(tenant -> db.sql("SELECT pg_advisory_xact_lock(hashtextextended($1,0))")
                        .bind(0, "conversation-create:" + tenant + ":" + creationId).then()
                        .then(Mono.defer(() -> findByTenantIdAndId(tenant, creationId)))
                        .switchIfEmpty(Mono.defer(() -> {
                            conversation.setId(creationId);
                            return insert(conversation, tenant).flatMap(saved -> replaceParticipants(saved).thenReturn(saved));
                        })));
    }

    private Mono<Void> replaceParticipants(Conversation conversation) {
        List<UUID> members = conversation.getParticipants() == null ? List.of()
                : conversation.getParticipants().stream().distinct().toList();
        return db.sql("DELETE FROM conversation_participants WHERE conversation_id=$1 AND tenant_id=$2")
                .bind(0, conversation.getId()).bind(1, conversation.getTenantId()).then()
                .thenMany(Flux.fromIterable(members).index().concatMap(member -> db.sql("""
                        INSERT INTO conversation_participants(conversation_id,tenant_id,participant_user_id,position)
                        VALUES($1,$2,$3,$4)
                        """).bind(0, conversation.getId()).bind(1, conversation.getTenantId())
                        .bind(2, member.getT2()).bind(3, Math.toIntExact(member.getT1())).then()))
                .then(setDirectPair(conversation, members))
                .then(Mono.fromRunnable(() -> conversation.setParticipants(members)));
    }

    /** Par canónico (menor, mayor) de una conversación directa, mantenido para la unicidad por institución. */
    private Mono<Void> setDirectPair(Conversation conversation, List<UUID> members) {
        List<UUID> ordered = members.stream().sorted().toList();
        if (!pe.edu.vallegrande.vgmsnotifications.domain.model.Conversation.DEFAULT_TYPE.equals(conversation.getType()) || ordered.size() != 2) return Mono.empty();
        return db.sql("""
                UPDATE conversations SET direct_min_user_id=$1, direct_max_user_id=$2
                WHERE id=$3 AND tenant_id=$4 AND type='direct'
                """).bind(0, ordered.get(0)).bind(1, ordered.get(1)).bind(2, conversation.getId())
                .bind(3, conversation.getTenantId()).then();
    }

    @Override
    public Mono<Conversation> findById(UUID id) {
        return RequestTenant.requireCurrentTenantId().flatMap(tenant -> db.sql(SELECT + "WHERE c.id=$1 AND c.tenant_id=$2")
                .bind(0, id).bind(1, tenant).map((row, metadata) -> mapRow(row)).one());
    }

    @Override
    public Mono<Conversation> findByTenantIdAndId(UUID tenantId, UUID id) {
        return RequestTenant.requireCurrentTenantId().filter(tenantId::equals)
                .flatMap(tenant -> db.sql(SELECT + "WHERE c.id=$1 AND c.tenant_id=$2")
                        .bind(0, id).bind(1, tenant).map((row, metadata) -> mapRow(row)).one());
    }

    @Override
    public Mono<Conversation> findByIdForUpdate(UUID id) {
        // Lock first, then read members in a fresh statement snapshot: a concurrent
        // membership change must not authorize a removed participant after lock wait.
        return RequestTenant.requireCurrentTenantId().flatMap(tenant -> db.sql(
                "SELECT id FROM conversations WHERE id=$1 AND tenant_id=$2 FOR UPDATE")
                .bind(0, id).bind(1, tenant).map(row -> row.get("id", UUID.class)).one().flatMap(this::findById));
    }

    @Override
    @Transactional
    public Mono<Conversation> setDeleted(UUID id, UUID actorId, boolean deleted) {
        return RequestTenant.requireCurrentTenantId().flatMap(tenant -> db.sql("""
                UPDATE conversations SET is_active=NOT $2,
                    deleted_at=CASE WHEN $2 THEN CURRENT_TIMESTAMP ELSE NULL END,
                    deleted_by=CASE WHEN $2 THEN $3 ELSE NULL END,
                    record_status=CASE WHEN $2 THEN 'I' ELSE 'A' END,
                    updated_at=CURRENT_TIMESTAMP,updated_by=CAST($3 AS TEXT)
                WHERE id=$1 AND tenant_id=$4 RETURNING id
                """).bind(0, id).bind(1, deleted).bind(2, actorId).bind(3, tenant)
                .map(row -> row.get("id", UUID.class)).one().flatMap(this::findById));
    }

    @Override
    public Flux<Conversation> findDeletedByTenantIdAndParticipant(UUID tenantId, UUID userId) {
        return db.sql(SELECT + """
                WHERE c.tenant_id=$1 AND EXISTS (SELECT 1 FROM conversation_participants p
                    WHERE p.conversation_id=c.id AND p.tenant_id=$1 AND p.participant_user_id=$2)
                    AND (c.deleted_at IS NOT NULL OR c.is_active=FALSE)
                ORDER BY c.deleted_at DESC NULLS LAST,c.updated_at DESC
                """).bind(0, tenantId).bind(1, userId).map((row, metadata) -> mapRow(row)).all();
    }

    @Override
    public Mono<Void> refreshMessageSummary(UUID id, UUID actorId) {
        return RequestTenant.requireCurrentTenantId().flatMap(tenant -> db.sql("""
                UPDATE conversations SET
                    message_count=(SELECT count(*) FROM conversation_messages WHERE conversation_id=$1 AND tenant_id=$3 AND deleted_at IS NULL),
                    last_message_at=(SELECT created_at FROM conversation_messages WHERE conversation_id=$1 AND tenant_id=$3 AND deleted_at IS NULL ORDER BY created_at DESC,id DESC LIMIT 1),
                    last_message_preview=COALESCE((SELECT left(body,%d) FROM conversation_messages WHERE conversation_id=$1 AND tenant_id=$3 AND deleted_at IS NULL ORDER BY created_at DESC,id DESC LIMIT 1),''),
                    updated_at=CURRENT_TIMESTAMP,updated_by=CAST($2 AS TEXT)
                WHERE id=$1 AND tenant_id=$3 AND is_active=TRUE AND deleted_at IS NULL
                """.formatted(Conversation.MAX_PREVIEW_LENGTH)).bind(0, id).bind(1, actorId).bind(2, tenant).then());
    }

    @Override
    public Flux<Conversation> findByParticipant(UUID userId) {
        return RequestTenant.requireCurrentTenantId().flatMapMany(tenant -> findByTenantIdAndParticipant(tenant, userId));
    }

    @Override
    public Mono<Conversation> findDirectBetween(UUID userA, UUID userB) {
        return RequestTenant.requireCurrentTenantId().flatMap(tenant -> findDirectBetween(tenant, userA, userB));
    }

    @Override
    public Flux<Conversation> findByTenantIdAndParticipant(UUID tenantId, UUID userId) {
        return db.sql(SELECT + """
                WHERE c.tenant_id=$1 AND c.is_active=TRUE AND c.deleted_at IS NULL
                    AND EXISTS (SELECT 1 FROM conversation_participants p
                        WHERE p.conversation_id=c.id AND p.tenant_id=$1 AND p.participant_user_id=$2)
                """).bind(0, tenantId).bind(1, userId).map((row, metadata) -> mapRow(row)).all();
    }

    @Override
    public Mono<Conversation> findDirectBetween(UUID tenantId, UUID userA, UUID userB) {
        return db.sql(SELECT + """
                WHERE c.tenant_id=$1 AND c.type='direct' AND c.is_active=TRUE AND c.deleted_at IS NULL
                    AND EXISTS (SELECT 1 FROM conversation_participants p WHERE p.conversation_id=c.id AND p.tenant_id=$1 AND p.participant_user_id=$2)
                    AND EXISTS (SELECT 1 FROM conversation_participants p WHERE p.conversation_id=c.id AND p.tenant_id=$1 AND p.participant_user_id=$3)
                ORDER BY c.created_at ASC LIMIT 1
                """).bind(0, tenantId).bind(1, userA).bind(2, userB).map((row, metadata) -> mapRow(row)).one();
    }

    private Conversation mapRow(Row row) {
        UUID[] participants = row.get("participant_ids", UUID[].class);
        var value = Conversation.restore(row.get("title", String.class), row.get("type", String.class),
                row.get("created_by", UUID.class), participants == null ? List.of() : java.util.Arrays.asList(participants),
                row.get("tenant_id", UUID.class), row.get("created_at", LocalDateTime.class));
        value.setId(row.get("id", UUID.class));value.setTitle(row.get("title", String.class));
        value.setType(row.get("type", String.class));value.setCreatedBy(row.get("created_by", UUID.class));
        value.setLastMessageAt(row.get("last_message_at", LocalDateTime.class));
        value.setLastMessagePreview(row.get("last_message_preview", String.class));
        value.setMessageCount(row.get("message_count", Integer.class));value.setIsActive(row.get("is_active", Boolean.class));
        value.setIsPinned(row.get("is_pinned", Boolean.class));value.setTenantId(row.get("tenant_id", UUID.class));
        value.setCreatedAt(row.get("created_at", LocalDateTime.class));value.setUpdatedAt(row.get("updated_at", LocalDateTime.class));
        value.setDeletedAt(row.get("deleted_at", LocalDateTime.class));value.setDeletedBy(row.get("deleted_by", UUID.class));
        value.setUpdatedBy(row.get("updated_by", String.class));
        UUID[] members = row.get("participant_ids", UUID[].class);
        value.setParticipants(members == null ? List.of() : java.util.Arrays.asList(members));
        return value;
    }
}
