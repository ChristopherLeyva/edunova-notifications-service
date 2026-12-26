package pe.edu.vallegrande.vgmsnotifications.infrastructure.adapter.in.rest.dto.response;

import java.time.LocalDate;
import java.util.UUID;

/** Falta reciente de un hijo que el apoderado todavía puede justificar. */
public record EligibleAbsenceResponse(
        Long attendanceId,
        UUID studentId,
        @com.fasterxml.jackson.annotation.JsonProperty("studentNombre") String studentName,
        @com.fasterxml.jackson.annotation.JsonProperty("fecha") LocalDate date,
        @com.fasterxml.jackson.annotation.JsonProperty("justificableHasta") LocalDate deadline) {
}
