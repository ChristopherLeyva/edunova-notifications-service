package pe.edu.vallegrande.vgmsnotifications.domain.model.result;

import pe.edu.vallegrande.vgmsnotifications.domain.model.Justification;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.UUID;

public record JustificationResult(UUID id, Long attendanceId, UUID studentId, String studentName,
        LocalDate absenceDate, String note, String evidenceUrl, String status, String rejectionReason,
        LocalDateTime createdAt, LocalDateTime approvedAt) {
    public static JustificationResult from(Justification value) {
        return new JustificationResult(value.getId(), value.getAttendanceId(), value.getStudentId(),
                value.getStudentName(), value.getAbsenceDate(), value.getNote(), value.getEvidenceUrl(),
                value.getStatus(), value.getRejectionReason(), value.getCreatedAt(), value.getApprovedAt());
    }
}
