package pe.edu.vallegrande.vgmsnotifications.domain.model;

import static pe.edu.vallegrande.vgmsnotifications.domain.model.NotificationDefaults.BUSINESS_ZONE;

import java.time.LocalDateTime;
import java.util.UUID;

public class NotificationQueue {

    public static final int DEFAULT_MAX_RETRIES = 3;

    private UUID id;

    private UUID recipientId;

    private String channel;

    private String notificationType;

    private String priority;

    private String status;

    private Integer retryCount;

    private Integer maxRetries;

    private String renderedTitle;

    private String renderedBody;

    private String lastError;

    private LocalDateTime nextRetryAt;

    private UUID tenantId;

    private LocalDateTime createdAt;

    private LocalDateTime updatedAt;

    private NotificationQueue() {}

    /** Reconstruye un elemento persistido de la cola. */
    public static NotificationQueue restore(UUID id, UUID recipientId, String channel, String notificationType) {
        if (id == null) {
            throw new pe.edu.vallegrande.vgmsnotifications.domain.exception.InvalidNotificationException(
                    "el elemento persistido de la cola requiere id");
        }
        NotificationQueue queue = new NotificationQueue();
        queue.id = id;
        queue.recipientId = recipientId;
        queue.channel = channel;
        queue.notificationType = notificationType;
        return queue;
    }

    private static String required(String value, String field) {
        if (value == null || value.isBlank()) {
            throw new pe.edu.vallegrande.vgmsnotifications.domain.exception.InvalidNotificationException(
                    field + " es obligatorio");
        }
        return value;
    }

    public NotificationQueue(UUID recipientId, String channel, String notificationType,
                              String priority,
                              String renderedTitle, String renderedBody) {
        if (recipientId == null) {
            throw new pe.edu.vallegrande.vgmsnotifications.domain.exception.InvalidNotificationException(
                    "el destinatario es obligatorio");
        }
        this.id = UUID.randomUUID();
        this.recipientId = recipientId;
        this.channel = required(channel, "el canal");
        this.notificationType = required(notificationType, "el tipo de notificación");
        this.priority = priority;
        this.renderedTitle = renderedTitle;
        this.renderedBody = required(renderedBody, "el mensaje");
        this.status = DeliveryStatus.PENDING.name();
        this.retryCount = 0;
        this.maxRetries = DEFAULT_MAX_RETRIES;
        this.createdAt = LocalDateTime.now(BUSINESS_ZONE);
        this.updatedAt = LocalDateTime.now(BUSINESS_ZONE);
    }

    public UUID getId() { return id; }
    public void setId(UUID id) { this.id = id; }
    public UUID getRecipientId() { return recipientId; }
    public String getChannel() { return channel; }
    public void setChannel(String channel) { this.channel = channel; }
    public String getNotificationType() { return notificationType; }
    public void setNotificationType(String notificationType) { this.notificationType = notificationType; }
    public String getPriority() { return priority; }
    public void setPriority(String priority) { this.priority = priority; }
    public String getStatus() { return status; }
    public Integer getRetryCount() { return retryCount; }
    public Integer getMaxRetries() { return maxRetries; }
    public String getLastError() { return lastError; }
    public LocalDateTime getNextRetryAt() { return nextRetryAt; }

    /** Entrega confirmada: sin error ni reintento pendiente. */
    public void markSent(LocalDateTime at) {
        if (at == null) {
            throw new pe.edu.vallegrande.vgmsnotifications.domain.exception.InvalidNotificationException(
                    "la entrega requiere fecha");
        }
        this.status = DeliveryStatus.SENT.name();
        this.lastError = null;
        this.nextRetryAt = null;
        this.updatedAt = at;
    }

    /** Reconstruye el progreso de reintentos leído de la base de datos. */
    public void restoreProgress(String status, Integer retryCount, Integer maxRetries,
                                String lastError, LocalDateTime nextRetryAt) {
        this.status = status;
        this.retryCount = retryCount;
        this.maxRetries = maxRetries;
        this.lastError = lastError;
        this.nextRetryAt = nextRetryAt;
    }
    public UUID getTenantId() { return tenantId; }
    public void setTenantId(UUID tenantId) { this.tenantId = tenantId; }
    public String getRenderedTitle() { return renderedTitle; }
    public void setRenderedTitle(String renderedTitle) { this.renderedTitle = renderedTitle; }
    public String getRenderedBody() { return renderedBody; }
    public void setRenderedBody(String renderedBody) { this.renderedBody = renderedBody; }
    public LocalDateTime getCreatedAt() { return createdAt; }
    public void setCreatedAt(LocalDateTime createdAt) { this.createdAt = createdAt; }
    public LocalDateTime getUpdatedAt() { return updatedAt; }
    public void setUpdatedAt(LocalDateTime updatedAt) { this.updatedAt = updatedAt; }
}
