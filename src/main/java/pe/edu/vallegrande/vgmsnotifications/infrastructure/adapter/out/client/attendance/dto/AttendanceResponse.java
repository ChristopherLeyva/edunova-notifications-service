package pe.edu.vallegrande.vgmsnotifications.infrastructure.adapter.out.client.attendance.dto;

import com.fasterxml.jackson.annotation.JsonAlias;
import com.fasterxml.jackson.annotation.JsonProperty;

public record AttendanceResponse(
        Long id,
        @JsonProperty("estudianteId") @JsonAlias("studentId") String studentId,
        @JsonProperty("estudianteNombre") String studentName,
        @JsonProperty("estado") String status,
        @JsonProperty("fecha") @JsonAlias("date") String date,
        @JsonProperty("justificacionNota") String justificationNote,
        @JsonProperty("justificacionFotoUrl") String justificationEvidenceUrl) {
}
