package pe.edu.vallegrande.vgmsnotifications.infrastructure.adapter.in.rest.dto.request;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;

public record IngestNotificationEventRequest(
        @NotBlank(message = "Indique el tipo de evento") @Pattern(regexp = pe.edu.vallegrande.vgmsnotifications.domain.model.NotificationLimits.TYPE_IDENTIFIER_PATTERN) String eventType,
        @NotBlank(message = "Indique el servicio que originó el evento") @Pattern(regexp = pe.edu.vallegrande.vgmsnotifications.domain.model.NotificationLimits.SOURCE_SERVICE_PATTERN) String sourceService,
        @jakarta.validation.Valid @NotNull(message = "Incluya los datos del evento") EventPayloadRequest payload) {
}
