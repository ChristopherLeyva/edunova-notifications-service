package pe.edu.vallegrande.vgmsnotifications.application.mapper;

import pe.edu.vallegrande.vgmsnotifications.application.dto.response.BroadcastResponse;
import pe.edu.vallegrande.vgmsnotifications.domain.model.BroadcastMessage;

/** Projects the persisted broadcast audit into the application result. */
public final class BroadcastResultMapper {
    private BroadcastResultMapper() { }

    public static BroadcastResponse toResponse(BroadcastMessage audit) {
        BroadcastResponse response = new BroadcastResponse();
        response.setId(audit.getId());
        response.setSenderUserId(audit.getSenderUserId());
        response.setSegmentType(audit.getSegmentType());
        response.setNotificationType(audit.getNotificationType());
        response.setRecipientCount(audit.getRecipientCount() != null ? audit.getRecipientCount() : 0);
        response.setStatus(audit.getStatus());
        response.setSentAt(audit.getSentAt());
        return response;
    }
}
