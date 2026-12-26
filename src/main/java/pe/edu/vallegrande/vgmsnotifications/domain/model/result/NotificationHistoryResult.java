package pe.edu.vallegrande.vgmsnotifications.domain.model.result;

import java.time.LocalDateTime;
import java.util.UUID;

/** Proyección del historial utilizada por los puertos del núcleo. */
public class NotificationHistoryResult {

    public NotificationHistoryResult() {}

    private UUID id;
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

    public NotificationHistoryResult(UUID id,UUID recipientId,UUID senderUserId,String channel,String notificationType,String title,String body,String status,String channelStatus,String errorMessage,LocalDateTime sentAt) {
        this.id = id;
        this.recipientId = recipientId;
        this.senderUserId = senderUserId;
        this.channel = channel;
        this.notificationType = notificationType;
        this.title = title;
        this.body = body;
        this.status = status;
        this.channelStatus = channelStatus;
        this.errorMessage = errorMessage;
        this.sentAt = sentAt;
    }

    public UUID getId() { return id; }
    public void setId(UUID id) { this.id = id; }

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
}
