package pe.edu.vallegrande.vgmsnotifications.infrastructure.adapter.out.persistence.postgres.entity;

import org.springframework.data.annotation.Id;
import org.springframework.data.relational.core.mapping.Column;
import org.springframework.data.relational.core.mapping.Table;

import java.time.LocalDateTime;
import java.util.UUID;

@Table("notification_inbox")
public class NotificationInboxEntity {

    @Id
    private UUID id;

    @Column("recipient_user_id")
    private UUID recipientUserId;

    @Column("sender_user_id")
    private UUID senderUserId;

    @Column("student_id")
    private UUID studentId;

    @Column("notification_type")
    private String notificationType;

    @Column("conversation_id")
    private UUID conversationId;

    @Column("title")
    private String title;

    @Column("body")
    private String body;

    @Column("channel")
    private String channel;

    @Column("idempotency_key")
    private String idempotencyKey;

    @Column("category")
    private String category;

    @Column("sub_category")
    private String subCategory;

    @Column("is_read")
    private Boolean isRead;

    @Column("read_at")
    private LocalDateTime readAt;

    @Column("metadata")
    private String metadata;

    @Column("type")
    private String type;

    @Column("priority")
    private String priority;

    @Column("is_acknowledged")
    private Boolean isAcknowledged;

    @Column("acknowledged_at")
    private LocalDateTime acknowledgedAt;

    @Column("scheduled_at")
    private LocalDateTime scheduledAt;

    @Column("summary")
    private String summary;

    @Column("tenant_id")
    private UUID tenantId;

    @Column("created_at")
    private LocalDateTime createdAt;

    public NotificationInboxEntity() {}

    public UUID getId() { return id; }
    public void setId(UUID id) { this.id = id; }
    public UUID getRecipientUserId() { return recipientUserId; }
    public void setRecipientUserId(UUID recipientUserId) { this.recipientUserId = recipientUserId; }
    public UUID getSenderUserId() { return senderUserId; }
    public void setSenderUserId(UUID senderUserId) { this.senderUserId = senderUserId; }
    public UUID getStudentId() { return studentId; }
    public void setStudentId(UUID studentId) { this.studentId = studentId; }
    public String getNotificationType() { return notificationType; }
    public void setNotificationType(String notificationType) { this.notificationType = notificationType; }
    public UUID getConversationId() { return conversationId; }
    public void setConversationId(UUID conversationId) { this.conversationId = conversationId; }
    public String getTitle() { return title; }
    public void setTitle(String title) { this.title = title; }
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
    public void setIsRead(Boolean isRead) { this.isRead = isRead; }
    public LocalDateTime getReadAt() { return readAt; }
    public void setReadAt(LocalDateTime readAt) { this.readAt = readAt; }
    public String getMetadata() { return metadata; }
    public void setMetadata(String metadata) { this.metadata = metadata; }
    public String getType() { return type; }
    public void setType(String type) { this.type = type; }
    public String getPriority() { return priority; }
    public void setPriority(String priority) { this.priority = priority; }
    public Boolean getIsAcknowledged() { return isAcknowledged; }
    public void setIsAcknowledged(Boolean isAcknowledged) { this.isAcknowledged = isAcknowledged; }
    public LocalDateTime getAcknowledgedAt() { return acknowledgedAt; }
    public void setAcknowledgedAt(LocalDateTime acknowledgedAt) { this.acknowledgedAt = acknowledgedAt; }
    public LocalDateTime getScheduledAt() { return scheduledAt; }
    public void setScheduledAt(LocalDateTime scheduledAt) { this.scheduledAt = scheduledAt; }
    public String getSummary() { return summary; }
    public void setSummary(String summary) { this.summary = summary; }
    public UUID getTenantId() { return tenantId; }
    public void setTenantId(UUID tenantId) { this.tenantId = tenantId; }
    public LocalDateTime getCreatedAt() { return createdAt; }
    public void setCreatedAt(LocalDateTime createdAt) { this.createdAt = createdAt; }
}
