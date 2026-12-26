package pe.edu.vallegrande.vgmsnotifications.infrastructure.adapter.out.persistence.postgres;

import pe.edu.vallegrande.vgmsnotifications.domain.port.out.NotificationResponseRepositoryPort;
import pe.edu.vallegrande.vgmsnotifications.domain.model.NotificationReply;
import pe.edu.vallegrande.vgmsnotifications.domain.exception.BusinessException;
import pe.edu.vallegrande.vgmsnotifications.domain.vo.FailureReason;
import pe.edu.vallegrande.vgmsnotifications.infrastructure.adapter.out.persistence.postgres.mapper.NotificationReplyRowMapper;
import pe.edu.vallegrande.vgmsnotifications.infrastructure.security.RequestTenant;
import org.springframework.r2dbc.core.DatabaseClient;
import org.springframework.stereotype.Repository;
import reactor.core.publisher.Flux;
import reactor.core.publisher.Mono;
import java.util.UUID;

@Repository
public class NotificationResponsePersistenceAdapter implements NotificationResponseRepositoryPort {

    private final DatabaseClient db;

    public NotificationResponsePersistenceAdapter(DatabaseClient db) {
        this.db = db;
    }

    @Override
    public Mono<NotificationReply> save(NotificationReply response) {
        // La institución autorizada es la del contexto; el objeto no puede aportar otra.
        return RequestTenant.requireCurrentTenantId()
                .filter(tenant -> response.getTenantId() == null || response.getTenantId().equals(tenant))
                .switchIfEmpty(Mono.error(new BusinessException(FailureReason.ACCESS_DENIED,
                        "Respuesta no disponible en la institución autorizada")))
                .flatMap(tenant -> response.getId() == null
                        ? insertReply(response, tenant)
                        : updateReply(response, tenant));
    }

    private Mono<NotificationReply> insertReply(NotificationReply response, UUID tenant) {
        response.setId(UUID.randomUUID());
        // response_text va vacio cuando el apoderado solo confirma el acuse.
        DatabaseClient.GenericExecuteSpec spec = db.sql("INSERT INTO notification_responses (id, notification_id, responder_user_id, response_type, response_text, tenant_id, created_at) VALUES ($1,$2,$3,$4,$5,$6,$7) ON CONFLICT (tenant_id, notification_id, responder_user_id) WHERE is_canonical DO NOTHING")
                .bind(0, response.getId()).bind(1, response.getNotificationId())
                .bind(2, response.getResponderUserId()).bind(3, response.getResponseType())
                .bind(6, response.getCreatedAt())
                .bind(5, tenant);
        spec = response.getResponseText() == null
                ? spec.bindNull(4, String.class) : spec.bind(4, response.getResponseText());
        return spec.fetch().rowsUpdated().flatMap(rows -> rows == 1 ? Mono.just(response) : Mono.empty());
    }

    private Mono<NotificationReply> updateReply(NotificationReply response, UUID tenant) {
        DatabaseClient.GenericExecuteSpec spec = db.sql("UPDATE notification_responses SET response_type=$2, response_text=$3 WHERE id=$1 AND tenant_id=$4 AND is_canonical")
                .bind(0, response.getId()).bind(1, response.getResponseType()).bind(3, tenant);
        spec = response.getResponseText() == null
                ? spec.bindNull(2, String.class) : spec.bind(2, response.getResponseText());
        return spec.fetch().rowsUpdated().flatMap(rows -> rows == 1 ? Mono.just(response) : Mono.empty());
    }

    @Override
    public Flux<NotificationReply> findByTenantIdAndNotificationId(UUID tenantId, UUID notificationId) {
        if (notificationId == null) return Flux.empty();
        return db.sql("SELECT * FROM notification_responses WHERE is_canonical AND tenant_id = $1 AND notification_id = $2 ORDER BY created_at ASC")
                .bind(0, tenantId).bind(1, notificationId).map((row, meta) -> NotificationReplyRowMapper.toDomain(row)).all();
    }

    @Override
    public Mono<Long> countByTenantIdAndNotificationId(UUID tenantId, UUID notificationId) {
        return db.sql("SELECT COUNT(*) FROM notification_responses WHERE is_canonical AND tenant_id = $1 AND notification_id = $2")
                .bind(0, tenantId).bind(1, notificationId).map(row -> row.get(0, Long.class)).one();
    }

    @Override
    public Mono<Boolean> existsByTenantIdAndNotificationIdAndResponderUserId(UUID tenantId, UUID notificationId, UUID userId) {
        return db.sql("SELECT COUNT(*) FROM notification_responses WHERE is_canonical AND tenant_id = $1 AND notification_id = $2 AND responder_user_id = $3")
                .bind(0, tenantId).bind(1, notificationId).bind(2, userId)
                .map(row -> row.get(0, Long.class)).one().map(count -> count > 0);
    }

}
