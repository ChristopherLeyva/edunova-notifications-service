package pe.edu.vallegrande.vgmsnotifications.infrastructure.adapter.in.rest.dto.response;

import java.time.LocalDateTime;
import java.util.UUID;

public class ConversationMessageLifecycleResponse extends ConversationMessageResponse {
    private LocalDateTime editedAt;
    private LocalDateTime deletedAt;
    private UUID deletedBy;
    private String source;

    public LocalDateTime getEditedAt() { return editedAt; }
    public void setEditedAt(LocalDateTime value) { editedAt = value; }
    public LocalDateTime getDeletedAt() { return deletedAt; }
    public void setDeletedAt(LocalDateTime value) { deletedAt = value; }
    public UUID getDeletedBy() { return deletedBy; }
    public void setDeletedBy(UUID value) { deletedBy = value; }
    public String getSource() { return source; }
    public void setSource(String value) { source = value; }
}
