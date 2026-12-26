package pe.edu.vallegrande.vgmsnotifications.domain.model;

import pe.edu.vallegrande.vgmsnotifications.domain.exception.BusinessException;
import pe.edu.vallegrande.vgmsnotifications.domain.vo.FailureReason;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.UUID;

public class Justification {

    public static final String STATUS_PENDING = "PENDIENTE";
    public static final String STATUS_APPROVED = "APROBADA";
    public static final String STATUS_REJECTED = "RECHAZADA";

    public static final int MAX_NOTE_LENGTH = 500;
    public static final int MAX_EVIDENCE_URL_LENGTH = 1000;

    private UUID id;
    private Long attendanceId;
    private UUID studentId;
    private String studentName;
    private UUID parentId;
    private LocalDate absenceDate;
    private String note;
    private String evidenceUrl;
    private String status;
    private String rejectionReason;
    private UUID approvedBy;
    private LocalDateTime approvedAt;
    private UUID tenantId;
    private LocalDateTime createdAt;
    private LocalDateTime updatedAt;

    public Justification(UUID id,Long attendanceId,UUID studentId,String studentName,UUID parentId,LocalDate absenceDate,String note,String evidenceUrl,String status,String rejectionReason,UUID approvedBy,LocalDateTime approvedAt,UUID tenantId,LocalDateTime createdAt,LocalDateTime updatedAt) {
        if (id == null || attendanceId == null || attendanceId <= 0 || studentId == null || parentId == null
                || tenantId == null || absenceDate == null || createdAt == null || updatedAt == null
                || note == null || note.isBlank() || note.length() > MAX_NOTE_LENGTH || evidenceUrl == null
                || !evidenceUrl.trim().startsWith("https://") || evidenceUrl.length() > MAX_EVIDENCE_URL_LENGTH
                || status == null || !java.util.Set.of(STATUS_PENDING, STATUS_APPROVED, STATUS_REJECTED).contains(status)) {
            throw new BusinessException("Los datos de la solicitud no son válidos");
        }
        this.id = ModelRules.identifier(id);
        if (attendanceId == null || attendanceId <= 0) throw new BusinessException("La asistencia no es válida");
        this.attendanceId = attendanceId;
        this.studentId = ModelRules.identifier(studentId);
        this.studentName = studentName;
        this.parentId = ModelRules.identifier(parentId);
        this.absenceDate = ModelRules.required(absenceDate);
        this.note = ModelRules.text(note, MAX_NOTE_LENGTH);
        this.evidenceUrl = evidenceUrl(evidenceUrl);
        this.status = validStatus(status);
        this.rejectionReason = rejectionReason;
        this.approvedBy = approvedBy;
        this.approvedAt = approvedAt;
        this.tenantId = ModelRules.identifier(tenantId);
        this.createdAt = ModelRules.required(createdAt);
        this.updatedAt = ModelRules.required(updatedAt);
    }

    public void review(String nextStatus, String reason, UUID reviewer, LocalDateTime reviewedAt) {
        if (!STATUS_PENDING.equals(status)) throw new BusinessException(
                FailureReason.CONFLICT, "La solicitud ya fue procesada");
        if (reviewer == null || reviewedAt == null || (!STATUS_APPROVED.equals(nextStatus) && !STATUS_REJECTED.equals(nextStatus))) {
            throw new BusinessException("La revisión no es válida");
        }
        if (STATUS_REJECTED.equals(nextStatus) && (reason == null || reason.isBlank() || reason.length() > MAX_NOTE_LENGTH)) {
            throw new BusinessException("Indique un motivo de rechazo válido");
        }
        status = nextStatus;
        rejectionReason = STATUS_REJECTED.equals(nextStatus) ? reason.trim() : null;
        if (STATUS_APPROVED.equals(nextStatus)) { approvedBy = reviewer; approvedAt = reviewedAt; }
        updatedAt = reviewedAt;
    }

    public static Justification request(UUID id, Long attendanceId, UUID studentId, String studentName,
            UUID parentId, LocalDate absenceDate, String note, String evidenceUrl, UUID tenantId, LocalDateTime now) {
        return new Justification(id, attendanceId, studentId, studentName, parentId, absenceDate,
                note, evidenceUrl, STATUS_PENDING, null, null, null, tenantId, now, now);
    }

    private static String validStatus(String status) {
        if (status == null || !java.util.Set.of(STATUS_PENDING, STATUS_APPROVED, STATUS_REJECTED).contains(status)) {
            throw new BusinessException("El estado no es válido");
        }
        return status;
    }

    private static String evidenceUrl(String value) {
        String url = ModelRules.text(value, MAX_EVIDENCE_URL_LENGTH);
        if (!url.startsWith("https://")) throw new BusinessException("La evidencia no es válida");
        return url;
    }

    public UUID getId() { return id; }
    public void setId(UUID id) { this.id = ModelRules.identifier(id); }

    public Long getAttendanceId() { return attendanceId; }
    public void setAttendanceId(Long attendanceId) { if (attendanceId == null || attendanceId <= 0) throw new BusinessException("La asistencia no es válida");
        this.attendanceId = attendanceId; }

    public UUID getStudentId() { return studentId; }
    public void setStudentId(UUID studentId) { this.studentId = ModelRules.identifier(studentId); }

    public String getStudentName() { return studentName; }
    public void setStudentName(String studentName) { this.studentName = studentName; }

    public UUID getParentId() { return parentId; }
    public void setParentId(UUID parentId) { this.parentId = ModelRules.identifier(parentId); }

    public LocalDate getAbsenceDate() { return absenceDate; }
    public void setAbsenceDate(LocalDate absenceDate) { this.absenceDate = ModelRules.required(absenceDate); }

    public String getNote() { return note; }
    public void setNote(String note) { this.note = ModelRules.text(note, MAX_NOTE_LENGTH); }

    public String getEvidenceUrl() { return evidenceUrl; }
    public void setEvidenceUrl(String evidenceUrl) { this.evidenceUrl = evidenceUrl(evidenceUrl); }

    public String getStatus() { return status; }
    public void setStatus(String status) { this.status = validStatus(status); }

    public String getRejectionReason() { return rejectionReason; }
    public void setRejectionReason(String rejectionReason) { this.rejectionReason = rejectionReason; }

    public UUID getApprovedBy() { return approvedBy; }
    public void setApprovedBy(UUID approvedBy) { this.approvedBy = approvedBy; }

    public LocalDateTime getApprovedAt() { return approvedAt; }
    public void setApprovedAt(LocalDateTime approvedAt) { this.approvedAt = approvedAt; }

    public UUID getTenantId() { return tenantId; }
    public void setTenantId(UUID tenantId) { this.tenantId = ModelRules.identifier(tenantId); }

    public LocalDateTime getCreatedAt() { return createdAt; }
    public void setCreatedAt(LocalDateTime createdAt) { this.createdAt = ModelRules.required(createdAt); }

    public LocalDateTime getUpdatedAt() { return updatedAt; }
    public void setUpdatedAt(LocalDateTime updatedAt) { this.updatedAt = ModelRules.required(updatedAt); }
}
