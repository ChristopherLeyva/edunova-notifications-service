package pe.edu.vallegrande.vgmsnotifications.infrastructure.adapter.in.rest.dto.response;

import java.util.List;
import java.util.UUID;

public class BroadcastRecipientsResponse {

    @com.fasterxml.jackson.annotation.JsonProperty("destinatariosIds") private List<UUID> recipientIds;
    private int total;
    private String segmentType;

    public BroadcastRecipientsResponse() {}

    public BroadcastRecipientsResponse(List<UUID> recipientIds, int total, String segmentType) {
        this.recipientIds = recipientIds;
        this.total = total;
        this.segmentType = segmentType;
    }

    public List<UUID> getRecipientIds() { return recipientIds; }
    public void setRecipientIds(List<UUID> recipientIds) { this.recipientIds = recipientIds; }
    public int getTotal() { return total; }
    public void setTotal(int total) { this.total = total; }
    public String getSegmentType() { return segmentType; }
    public void setSegmentType(String segmentType) { this.segmentType = segmentType; }
}
