package pe.edu.vallegrande.vgmsnotifications.infrastructure.adapter.in.rest.dto.request;

import jakarta.validation.constraints.NotNull;
import java.util.UUID;
import pe.edu.vallegrande.vgmsnotifications.infrastructure.config.ValidUuid;

public record ConfirmNotificationRequest(@NotNull @ValidUuid UUID userId) {
}
