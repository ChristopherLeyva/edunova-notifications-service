package pe.edu.vallegrande.vgmsnotifications.infrastructure.adapter.in.rest.dto.response;

import com.fasterxml.jackson.annotation.JsonProperty;

import java.time.LocalDateTime;
import java.util.UUID;

public class HistoryResponse {

    private UUID id;
    @com.fasterxml.jackson.annotation.JsonProperty("destinatarioId") private UUID recipientId;
    private UUID senderUserId;
    @com.fasterxml.jackson.annotation.JsonProperty("canal") private String channel;
    @com.fasterxml.jackson.annotation.JsonProperty("tipo") private String notificationType;
    @com.fasterxml.jackson.annotation.JsonProperty("titulo") private String title;
    @com.fasterxml.jackson.annotation.JsonProperty("cuerpo") private String body;
    @com.fasterxml.jackson.annotation.JsonProperty("estado") private String status;
    private String channelStatus;
    private String errorMessage;
    private LocalDateTime sentAt;

    public HistoryResponse() {}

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
    @JsonProperty("channelStatus")
    public String getChannelStatus() { return channelStatus; }
    public void setChannelStatus(String channelStatus) { this.channelStatus = channelStatus; }
    @JsonProperty("errorMessage")
    public String getErrorMessage() { return errorMessage; }
    public void setErrorMessage(String errorMessage) { this.errorMessage = errorMessage; }
    public LocalDateTime getSentAt() { return sentAt; }
    public void setSentAt(LocalDateTime sentAt) { this.sentAt = sentAt; }
}
