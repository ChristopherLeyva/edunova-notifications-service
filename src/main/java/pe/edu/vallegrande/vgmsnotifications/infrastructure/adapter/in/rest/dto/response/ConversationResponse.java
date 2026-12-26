package pe.edu.vallegrande.vgmsnotifications.infrastructure.adapter.in.rest.dto.response;

import java.time.LocalDateTime;
import java.util.List;
import java.util.UUID;

public class ConversationResponse {
    private UUID id;
    private String title;
    private String type;
    private UUID createdBy;
    private List<UUID> participants;
    private LocalDateTime lastMessageAt;
    private String lastMessagePreview;
    private Integer messageCount;
    private Boolean isActive;
    private Boolean isPinned;
    private UUID tenantId;
    private LocalDateTime createdAt;
    private LocalDateTime updatedAt;

    public ConversationResponse() {}

    public UUID getId() { return id; }
    public void setId(UUID id) { this.id = id; }
    public String getTitle() { return title; }
    public void setTitle(String title) { this.title = title; }
    public String getType() { return type; }
    public void setType(String type) { this.type = type; }
    public UUID getCreatedBy() { return createdBy; }
    public void setCreatedBy(UUID createdBy) { this.createdBy = createdBy; }
    public List<UUID> getParticipants() { return participants; }
    public void setParticipants(List<UUID> participants) { this.participants = participants; }
    public LocalDateTime getLastMessageAt() { return lastMessageAt; }
    public void setLastMessageAt(LocalDateTime lastMessageAt) { this.lastMessageAt = lastMessageAt; }
    public String getLastMessagePreview() { return lastMessagePreview; }
    public void setLastMessagePreview(String lastMessagePreview) { this.lastMessagePreview = lastMessagePreview; }
    public Integer getMessageCount() { return messageCount; }
    public void setMessageCount(Integer messageCount) { this.messageCount = messageCount; }
    public Boolean getIsActive() { return isActive; }
    public void setIsActive(Boolean isActive) { this.isActive = isActive; }
    public Boolean getIsPinned() { return isPinned; }
    public void setIsPinned(Boolean isPinned) { this.isPinned = isPinned; }
    public UUID getTenantId() { return tenantId; }
    public void setTenantId(UUID tenantId) { this.tenantId = tenantId; }
    public LocalDateTime getCreatedAt() { return createdAt; }
    public void setCreatedAt(LocalDateTime createdAt) { this.createdAt = createdAt; }
    public LocalDateTime getUpdatedAt() { return updatedAt; }
    public void setUpdatedAt(LocalDateTime updatedAt) { this.updatedAt = updatedAt; }
}
