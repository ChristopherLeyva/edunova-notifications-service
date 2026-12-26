package pe.edu.vallegrande.vgmsnotifications.domain.model;

import static pe.edu.vallegrande.vgmsnotifications.domain.model.NotificationDefaults.BUSINESS_ZONE;

import java.time.LocalDateTime;
import java.util.UUID;

public class NotificationInbox {
    public static final int MAX_TITLE_LENGTH = NotificationLimits.MAX_TITLE_LENGTH;

    private UUID id;

    private UUID recipientUserId;

    private UUID senderUserId;

    private UUID studentId;

    private String notificationType;

    private UUID conversationId;

    private String title;

    private String body;

    private String channel;

    private String idempotencyKey;

    private String category;

    private String subCategory;

    private Boolean isRead;

    private LocalDateTime readAt;

    private String metadata;

    private String type;

    private String priority;

    private Boolean isAcknowledged;

    private LocalDateTime acknowledgedAt;

    private String[] tags;

    private LocalDateTime scheduledAt;

    private String summary;

    private UUID tenantId;

    private LocalDateTime createdAt;

    private NotificationInbox() {}

    /**
     * Crea un aviso nuevo para un destinatario. El destinatario es obligatorio y nace
     * sin leer ni confirmar: el estado solo cambia con {@link #markRead()} y
     * {@link #acknowledge(LocalDateTime)}.
     */
    public static NotificationInbox create(UUID recipientUserId, UUID tenantId, LocalDateTime createdAt) {
        if (recipientUserId == null) {
            throw new pe.edu.vallegrande.vgmsnotifications.domain.exception.InvalidNotificationException(
                    "el destinatario es obligatorio");
        }
        NotificationInbox inbox = new NotificationInbox();
        inbox.recipientUserId = recipientUserId;
        inbox.tenantId = tenantId;
        inbox.isRead = false;
        inbox.isAcknowledged = false;
        inbox.createdAt = createdAt == null ? LocalDateTime.now(BUSINESS_ZONE) : createdAt;
        return inbox;
    }

    /** Reconstruye un aviso persistido con su estado de lectura y confirmación. */
    public static NotificationInbox restore(UUID id, UUID recipientUserId, Boolean isRead, LocalDateTime readAt,
            Boolean isAcknowledged, LocalDateTime acknowledgedAt) {
        if (id == null || recipientUserId == null) {
            throw new pe.edu.vallegrande.vgmsnotifications.domain.exception.InvalidNotificationException(
                    "el aviso persistido requiere id y destinatario");
        }
        NotificationInbox inbox = new NotificationInbox();
        inbox.id = id;
        inbox.recipientUserId = recipientUserId;
        inbox.isRead = Boolean.TRUE.equals(isRead);
        inbox.readAt = readAt;
        inbox.isAcknowledged = Boolean.TRUE.equals(isAcknowledged);
        inbox.acknowledgedAt = acknowledgedAt;
        return inbox;
    }

    /** Marca el aviso como leído; repetirlo conserva la fecha de la primera lectura. */
    public void markRead() {
        if (Boolean.TRUE.equals(isRead) && readAt != null) {
            return;
        }
        this.isRead = true;
        this.readAt = LocalDateTime.now(BUSINESS_ZONE);
    }

    /** El destinatario confirma el aviso (independiente de la lectura). */
    public void acknowledge(LocalDateTime at) {
        this.isAcknowledged = true;
        this.acknowledgedAt = at == null ? LocalDateTime.now(BUSINESS_ZONE) : at;
    }

    public UUID getId() { return id; }
    public void setId(UUID id) { this.id = id; }
    public UUID getRecipientUserId() { return recipientUserId; }
    public UUID getSenderUserId() { return senderUserId; }
    public void setSenderUserId(UUID senderUserId) { this.senderUserId = senderUserId; }
    public UUID getStudentId() { return studentId; }
    public void setStudentId(UUID studentId) { this.studentId = studentId; }
    public String getNotificationType() { return notificationType; }
    public void setNotificationType(String notificationType) { this.notificationType = notificationType; }
    public UUID getConversationId() { return conversationId; }
    public void setConversationId(UUID conversationId) { this.conversationId = conversationId; }
    public String getTitle() { return title; }
    public void setTitle(String title) {
        if (title != null && title.length() > MAX_TITLE_LENGTH) {
            throw new pe.edu.vallegrande.vgmsnotifications.domain.exception.InvalidNotificationException(
                    "El título no puede superar " + MAX_TITLE_LENGTH + " caracteres");
        }
        this.title = title;
    }
    public String getBody() { return body; }
    public void setBody(String body) { this.body = body; }
    public String getChannel() { return channel; }
    public void setChannel(String channel) { this.channel = channel; }
    public String getIdempotencyKey() { return idempotencyKey; }
    public void setIdempotencyKey(String idempotencyKey) { this.idempotencyKey = idempotencyKey; }
    public String getCategory() { return category; }
    public void setCategory(String category) { this.category = category; }
    public String getSubCategory() { return subCategory; }
    public void setSubCategory(String subCategory) { this.subCategory = subCategory; }
    public Boolean getIsRead() { return isRead; }
    public LocalDateTime getReadAt() { return readAt; }
    public String getMetadata() { return metadata; }
    public void setMetadata(String metadata) { this.metadata = metadata; }
    public String getType() { return type; }
    public void setType(String type) { this.type = type; }
    public String getPriority() { return priority; }
    public void setPriority(String priority) { this.priority = priority; }
    public Boolean getIsAcknowledged() { return isAcknowledged; }
    public LocalDateTime getAcknowledgedAt() { return acknowledgedAt; }
    public String[] getTags() { return tags; }
    public void setTags(String[] tags) { this.tags = tags; }
    public LocalDateTime getScheduledAt() { return scheduledAt; }
    public void setScheduledAt(LocalDateTime scheduledAt) { this.scheduledAt = scheduledAt; }
    public String getSummary() { return summary; }
    public void setSummary(String summary) { this.summary = summary; }
    public UUID getTenantId() { return tenantId; }
    public void setTenantId(UUID tenantId) { this.tenantId = tenantId; }
    public LocalDateTime getCreatedAt() { return createdAt; }
    public void setCreatedAt(LocalDateTime createdAt) { this.createdAt = createdAt; }
}
