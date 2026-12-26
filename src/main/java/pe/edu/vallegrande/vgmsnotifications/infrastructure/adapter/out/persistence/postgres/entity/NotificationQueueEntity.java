package pe.edu.vallegrande.vgmsnotifications.infrastructure.adapter.out.persistence.postgres.entity;

import static pe.edu.vallegrande.vgmsnotifications.domain.model.NotificationDefaults.BUSINESS_ZONE;

import org.springframework.data.annotation.Id;
import org.springframework.data.relational.core.mapping.Column;
import org.springframework.data.relational.core.mapping.Table;

import java.time.LocalDateTime;
import java.util.UUID;

@Table("notification_queue")
public class NotificationQueueEntity {

    @Id
    private UUID id;

    @Column("recipient_id")
    private UUID recipientId;

    @Column("channel")
    private String channel;

    @Column("notification_type")
    private String notificationType;

    @Column("priority")
    private String priority;

    @Column("status")
    private String status;

    @Column("retry_count")
    private Integer retryCount;

    @Column("max_retries")
    private Integer maxRetries;

    @Column("rendered_title")
    @jakarta.validation.constraints.Size(max = pe.edu.vallegrande.vgmsnotifications.domain.model.NotificationLimits.MAX_RENDERED_TITLE_LENGTH)
    private String renderedTitle;

    @Column("rendered_body")
    private String renderedBody;

    @Column("last_error")
    private String lastError;

    @Column("next_retry_at")
    private LocalDateTime nextRetryAt;

    @Column("tenant_id")
    private UUID tenantId;

    @Column("created_at")
    private LocalDateTime createdAt;

    @Column("updated_at")
    private LocalDateTime updatedAt;

    public NotificationQueueEntity() {}

    public NotificationQueueEntity(UUID recipientId, String channel, String notificationType,
                              String priority,
                              String renderedTitle, String renderedBody) {
        this.id = UUID.randomUUID();
        this.recipientId = recipientId;
        this.channel = channel;
        this.notificationType = notificationType;
        this.priority = priority;
        this.renderedTitle = renderedTitle;
        this.renderedBody = renderedBody;
        this.status = pe.edu.vallegrande.vgmsnotifications.domain.model.DeliveryStatus.PENDING.name();
        this.retryCount = 0;
        this.maxRetries = 3;
        this.createdAt = LocalDateTime.now(BUSINESS_ZONE);
        this.updatedAt = LocalDateTime.now(BUSINESS_ZONE);
    }

    public UUID getId() { return id; }
    public void setId(UUID id) { this.id = id; }
    public UUID getRecipientId() { return recipientId; }
    public void setRecipientId(UUID recipientId) { this.recipientId = recipientId; }
    public String getChannel() { return channel; }
    public void setChannel(String channel) { this.channel = channel; }
    public String getNotificationType() { return notificationType; }
    public void setNotificationType(String notificationType) { this.notificationType = notificationType; }
    public String getPriority() { return priority; }
    public void setPriority(String priority) { this.priority = priority; }
    public String getStatus() { return status; }
    public void setStatus(String status) { this.status = status; }
    public Integer getRetryCount() { return retryCount; }
    public void setRetryCount(Integer retryCount) { this.retryCount = retryCount; }
    public Integer getMaxRetries() { return maxRetries; }
    public void setMaxRetries(Integer maxRetries) { this.maxRetries = maxRetries; }
    public String getLastError() { return lastError; }
    public void setLastError(String lastError) { this.lastError = lastError; }
    public LocalDateTime getNextRetryAt() { return nextRetryAt; }
    public void setNextRetryAt(LocalDateTime nextRetryAt) { this.nextRetryAt = nextRetryAt; }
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
