package pe.edu.vallegrande.vgmsnotifications.infrastructure.adapter.in.rest.dto.response;

import pe.edu.vallegrande.vgmsnotifications.domain.model.Justification;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.UUID;

public record JustificationResponse(
        UUID id,
        Long attendanceId,
        UUID studentId,
        @com.fasterxml.jackson.annotation.JsonProperty("studentNombre") String studentName,
        @com.fasterxml.jackson.annotation.JsonProperty("fechaFalta") LocalDate absenceDate,
        @com.fasterxml.jackson.annotation.JsonProperty("nota") String note,
        @com.fasterxml.jackson.annotation.JsonProperty("fotoUrl") String evidenceUrl,
        @com.fasterxml.jackson.annotation.JsonProperty("estado") String status,
        @com.fasterxml.jackson.annotation.JsonProperty("motivoRechazo") String rejectionReason,
        @com.fasterxml.jackson.annotation.JsonProperty("creadoEn") LocalDateTime createdAt,
        @com.fasterxml.jackson.annotation.JsonProperty("aprobadoEn") LocalDateTime approvedAt) {

    public static JustificationResponse from(Justification r) {
        return new JustificationResponse(
                r.getId(),
                r.getAttendanceId(),
                r.getStudentId(),
                r.getStudentName(),
                r.getAbsenceDate(),
                r.getNote(),
                r.getEvidenceUrl(),
                r.getStatus(),
                r.getRejectionReason(),
                r.getCreatedAt(),
                r.getApprovedAt());
    }
}
