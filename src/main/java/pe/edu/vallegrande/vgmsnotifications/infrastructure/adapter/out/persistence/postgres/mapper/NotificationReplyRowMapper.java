package pe.edu.vallegrande.vgmsnotifications.infrastructure.adapter.out.persistence.postgres.mapper;

import io.r2dbc.spi.Row;
import pe.edu.vallegrande.vgmsnotifications.domain.model.NotificationReply;

import java.time.LocalDateTime;
import java.util.UUID;

/** Traduce nombres físicos de notification_responses al modelo de negocio. */
public final class NotificationReplyRowMapper {
    private NotificationReplyRowMapper() { }

    public static NotificationReply toDomain(Row row) {
        NotificationReply reply = new NotificationReply();
        reply.setId(row.get("id", UUID.class));
        reply.setNotificationId(row.get("notification_id", UUID.class));
        reply.setResponderUserId(row.get("responder_user_id", UUID.class));
        reply.setResponseType(row.get("response_type", String.class));
        reply.setResponseText(row.get("response_text", String.class));
        reply.setTenantId(row.get("tenant_id", UUID.class));
        reply.setCreatedAt(row.get("created_at", LocalDateTime.class));
        return reply;
    }
}
