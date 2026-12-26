package pe.edu.vallegrande.vgmsnotifications.infrastructure.adapter.in.rest.dto.response;

import java.time.LocalDateTime;
import java.util.UUID;

public class MobileAccessRequestResponse {

    private UUID requestId;
    private String requestProof;
    public String getRequestProof() { return requestProof; }
    public void setRequestProof(String value) { requestProof = value; }
    private String status;
    private LocalDateTime expiresAt;

    public MobileAccessRequestResponse() {}

    public MobileAccessRequestResponse(UUID requestId, String status, LocalDateTime expiresAt) {
        this.requestId = requestId;
        this.status = status;
        this.expiresAt = expiresAt;
    }

    public UUID getRequestId() { return requestId; }
    public void setRequestId(UUID requestId) { this.requestId = requestId; }
    public String getStatus() { return status; }
    public void setStatus(String status) { this.status = status; }
    public LocalDateTime getExpiresAt() { return expiresAt; }
    public void setExpiresAt(LocalDateTime expiresAt) { this.expiresAt = expiresAt; }
}
