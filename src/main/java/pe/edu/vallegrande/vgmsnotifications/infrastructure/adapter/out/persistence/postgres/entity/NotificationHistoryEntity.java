package pe.edu.vallegrande.vgmsnotifications.infrastructure.adapter.out.persistence.postgres.entity;

import org.springframework.data.annotation.Id;
import org.springframework.data.relational.core.mapping.Column;
import org.springframework.data.relational.core.mapping.Table;

import java.time.LocalDateTime;
import java.util.UUID;

@Table("notification_history")
public class NotificationHistoryEntity {

    @Id
    private UUID id;

    @Column("queue_id")
    private UUID queueId;

    @Column("recipient_id")
    private UUID recipientId;

    @Column("sender_user_id")
    private UUID senderUserId;

    @Column("channel")
    private String channel;

    @Column("notification_type")
    private String notificationType;

    @Column("title")
    private String title;

    @Column("body")
    private String body;

    @Column("status")
    private String status;

    @Column("channel_status")
    private String channelStatus;

    @Column("error_message")
    private String errorMessage;

    @Column("sent_at")
    private LocalDateTime sentAt;

    @Column("tenant_id")
    private UUID tenantId;

    public NotificationHistoryEntity() {}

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
    public void setStatus(String status) { this.status = status; }
    public String getChannelStatus() { return channelStatus; }
    public void setChannelStatus(String channelStatus) { this.channelStatus = channelStatus; }
    public String getErrorMessage() { return errorMessage; }
    public void setErrorMessage(String errorMessage) { this.errorMessage = errorMessage; }
    public LocalDateTime getSentAt() { return sentAt; }
    public void setSentAt(LocalDateTime sentAt) { this.sentAt = sentAt; }
    public UUID getTenantId() { return tenantId; }
    public void setTenantId(UUID tenantId) { this.tenantId = tenantId; }
}
