package pe.edu.vallegrande.vgmsnotifications.domain.model;

import java.time.LocalDate;

/** Información de asistencia requerida por el negocio de justificaciones. */
public record AttendanceRecord(Long id, String studentId, String studentName,
        String status, LocalDate date, String justificationNote, String justificationEvidenceUrl) {

    /** Estado tipado; vacío si Attendance envía un código desconocido. */
    public java.util.Optional<pe.edu.vallegrande.vgmsnotifications.domain.vo.AttendanceStatus> attendanceStatus() {
        return pe.edu.vallegrande.vgmsnotifications.domain.vo.AttendanceStatus.fromCode(status);
    }

    public boolean isAbsence() {
        return attendanceStatus().filter(pe.edu.vallegrande.vgmsnotifications.domain.vo.AttendanceStatus.ABSENT::equals).isPresent();
    }
}
