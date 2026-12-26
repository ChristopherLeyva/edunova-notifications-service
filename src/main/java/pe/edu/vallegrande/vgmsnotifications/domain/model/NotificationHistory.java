package pe.edu.vallegrande.vgmsnotifications.domain.model;

import java.time.LocalDateTime;
import java.util.UUID;
import pe.edu.vallegrande.vgmsnotifications.domain.exception.InvalidNotificationException;

public class NotificationHistory {

    /** Estado del canal cuando el aviso se entrega dentro de la aplicación. */
    public static final String IN_APP_CHANNEL_STATUS = "IN_APP";

    private UUID id;

    private UUID queueId;

    private UUID recipientId;

    private UUID senderUserId;

    private String channel;

    private String notificationType;

    private String title;

    private String body;

    private String status;

    private String channelStatus;

    private String errorMessage;

    private LocalDateTime sentAt;

    private UUID tenantId;

    public NotificationHistory() {}

    public UUID getId() { return id; }
    public void setId(UUID id) { this.id = id; }
    public UUID getQueueId() { return queueId; }
    public void setQueueId(UUID queueId) { this.queueId = queueId; }
    public UUID getRecipientId() { return recipientId; }
    public void setRecipientId(UUID recipientId) { this.recipientId = recipientId; }
    public UUID getSenderUserId() { return senderUserId; }
    public void setSenderUserId(UUID senderUserId) { this.senderUserId = senderUserId; }
    public String getChannel() { return channel; }
    public void setChannel(String channel) { this.channel = channel; }
    public String getNotificationType() { return notificationType; }
    public void setNotificationType(String notificationType) { this.notificationType = notificationType; }
    public String getTitle() { return title; }
    public void setTitle(String title) { this.title = title; }
    public String getBody() { return body; }
    public void setBody(String body) { this.body = body; }
    public String getStatus() { return status; }
    public String getChannelStatus() { return channelStatus; }
    public String getErrorMessage() { return errorMessage; }
    public LocalDateTime getSentAt() { return sentAt; }

    /** Registra la entrega: queda enviada, sin error y con su fecha. */
    public void markSent(LocalDateTime at) {
        if (at == null) throw new InvalidNotificationException("la entrega requiere fecha");
        this.status = DeliveryStatus.SENT.name();
        this.errorMessage = null;
        this.sentAt = at;
    }

    /** Resultado del canal externo; solo un estado de entrega conocido es válido. */
    public void recordChannelOutcome(DeliveryStatus outcome) {
        if (outcome == null) throw new InvalidNotificationException("el resultado del canal es obligatorio");
        this.channelStatus = outcome.name();
    }

    /** Reconstruye el estado de entrega leído de la base de datos. */
    public void restoreDelivery(String status, String channelStatus, String errorMessage, LocalDateTime sentAt) {
        this.status = status;
        this.channelStatus = channelStatus;
        this.errorMessage = errorMessage;
        this.sentAt = sentAt;
    }
    public UUID getTenantId() { return tenantId; }
    public void setTenantId(UUID tenantId) { this.tenantId = tenantId; }
}
