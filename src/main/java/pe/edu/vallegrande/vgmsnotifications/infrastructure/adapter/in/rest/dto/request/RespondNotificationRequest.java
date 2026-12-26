package pe.edu.vallegrande.vgmsnotifications.infrastructure.adapter.in.rest.dto.request;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import java.util.UUID;
import pe.edu.vallegrande.vgmsnotifications.infrastructure.config.ValidUuid;

public record RespondNotificationRequest(
        @NotNull @ValidUuid UUID userId,
        @NotBlank @Pattern(regexp = "acknowledged|question",
                message = "El tipo de respuesta debe ser acknowledged o question") String responseType,
        @Size(max = pe.edu.vallegrande.vgmsnotifications.domain.model.NotificationReply.MAX_RESPONSE_TEXT_LENGTH) String responseText) {
}
