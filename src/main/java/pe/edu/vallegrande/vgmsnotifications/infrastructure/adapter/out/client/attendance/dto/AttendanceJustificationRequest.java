package pe.edu.vallegrande.vgmsnotifications.infrastructure.adapter.out.client.attendance.dto;

public record AttendanceJustificationRequest(@com.fasterxml.jackson.annotation.JsonProperty("estado") String status, @com.fasterxml.jackson.annotation.JsonProperty("justificacionNota") String justificationNote,
                                             @com.fasterxml.jackson.annotation.JsonProperty("justificacionFotoUrl") String justificationEvidenceUrl, @com.fasterxml.jackson.annotation.JsonProperty("motivoCambio") String changeReason) {
}
