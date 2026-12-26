package pe.edu.vallegrande.vgmsnotifications.application.dto.response;

import java.time.LocalDateTime;
import java.util.UUID;

public class BroadcastResponse {

    private UUID id;
    private UUID senderUserId;
    private String segmentType;
    @com.fasterxml.jackson.annotation.JsonProperty("tipo") private String notificationType;
    private int recipientCount;
    private String status;
    private LocalDateTime sentAt;

    public BroadcastResponse() {}

    public UUID getId() { return id; }
    public void setId(UUID id) { this.id = id; }
    public UUID getSenderUserId() { return senderUserId; }
    public void setSenderUserId(UUID senderUserId) { this.senderUserId = senderUserId; }
    public String getSegmentType() { return segmentType; }
    public void setSegmentType(String segmentType) { this.segmentType = segmentType; }
    public String getNotificationType() { return notificationType; }
    public void setNotificationType(String notificationType) { this.notificationType = notificationType; }
    public int getRecipientCount() { return recipientCount; }
    public void setRecipientCount(int recipientCount) { this.recipientCount = recipientCount; }
    public String getStatus() { return status; }
    public void setStatus(String status) { this.status = status; }
    public LocalDateTime getSentAt() { return sentAt; }
    public void setSentAt(LocalDateTime sentAt) { this.sentAt = sentAt; }
}
