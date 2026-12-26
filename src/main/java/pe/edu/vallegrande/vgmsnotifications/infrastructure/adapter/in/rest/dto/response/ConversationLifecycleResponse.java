package pe.edu.vallegrande.vgmsnotifications.infrastructure.adapter.in.rest.dto.response;

import java.time.LocalDateTime;
import java.util.UUID;

/** Additive lifecycle view; the original response remains a historical contract. */
public class ConversationLifecycleResponse extends ConversationResponse {
    private LocalDateTime deletedAt;
    private UUID deletedBy;
    private String updatedBy;

    public LocalDateTime getDeletedAt() { return deletedAt; }
    public void setDeletedAt(LocalDateTime value) { deletedAt = value; }
    public UUID getDeletedBy() { return deletedBy; }
    public void setDeletedBy(UUID value) { deletedBy = value; }
    public String getUpdatedBy() { return updatedBy; }
    public void setUpdatedBy(String value) { updatedBy = value; }
}
