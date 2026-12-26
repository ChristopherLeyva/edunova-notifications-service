package pe.edu.vallegrande.vgmsnotifications.infrastructure.adapter.in.rest.dto.response;

import java.util.UUID;

public record AcknowledgmentResponse(String status, UUID notificationId) {
}
