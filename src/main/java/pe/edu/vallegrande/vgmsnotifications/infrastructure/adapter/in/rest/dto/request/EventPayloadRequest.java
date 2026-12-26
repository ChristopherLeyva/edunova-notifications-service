package pe.edu.vallegrande.vgmsnotifications.infrastructure.adapter.in.rest.dto.request;

import java.math.BigDecimal;
import pe.edu.vallegrande.vgmsnotifications.domain.vo.Grade;
import java.time.LocalDate;
import java.util.UUID;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.DecimalMax;
import jakarta.validation.constraints.Pattern;
import com.fasterxml.jackson.annotation.JsonProperty;
import com.fasterxml.jackson.annotation.JsonInclude;

@JsonInclude(JsonInclude.Include.NON_NULL)
public record EventPayloadRequest(
        @NotNull UUID studentId,
        @Positive Long attendanceId,
        LocalDate date,
        @Pattern(regexp = "P|F|T|J") String status,
        @DecimalMin(Grade.MIN) @DecimalMax(Grade.MAX) BigDecimal grade,
        @Positive Long courseId,
        @Positive Long evaluationId,
        @Positive Long academicYearId,
        UUID eventId,
        UUID tenantId,
        @JsonProperty("tenant_id") UUID tenantIdentifier,
        UUID institutionId) {
    @com.fasterxml.jackson.annotation.JsonAnySetter
    public void rejectUnknownField(String field, com.fasterxml.jackson.databind.JsonNode value) {
        throw new IllegalArgumentException("El contenido del evento incluye campos no admitidos");
    }
}
