package pe.edu.vallegrande.vgmsnotifications.infrastructure.adapter.out.client.attendance.mapper;

import java.time.LocalDate;
import pe.edu.vallegrande.vgmsnotifications.domain.model.AttendanceRecord;
import pe.edu.vallegrande.vgmsnotifications.domain.model.result.StudentAttendanceResult;
import pe.edu.vallegrande.vgmsnotifications.infrastructure.adapter.out.client.attendance.dto.AttendanceJustificationRequest;
import pe.edu.vallegrande.vgmsnotifications.infrastructure.adapter.out.client.attendance.dto.AttendanceResponse;
import pe.edu.vallegrande.vgmsnotifications.infrastructure.adapter.out.client.attendance.dto.AttendanceSummaryResponse;

public final class AttendanceMapper {
    /** Longitud de una fecha ISO yyyy-MM-dd. */
    private static final int ISO_DATE_LENGTH = 10;
    public static StudentAttendanceResult toSummary(AttendanceSummaryResponse response) {
        return new StudentAttendanceResult(
                response.studentId(), response.studentName(), response.startDate(), response.endDate(),
                response.total(), response.present(), response.absent(), response.late(), response.lateJustified(),
                response.justified(), response.attendanceRate());
    }

    private AttendanceMapper() {
    }

    public static AttendanceRecord toDomain(AttendanceResponse response) {
        return new AttendanceRecord(response.id(), response.studentId(), response.studentName(),
                response.status(), parseDate(response.date()), response.justificationNote(),
                response.justificationEvidenceUrl());
    }

    public static AttendanceJustificationRequest toRequest(String note, String evidenceUrl, String reason) {
        return new AttendanceJustificationRequest(
                pe.edu.vallegrande.vgmsnotifications.domain.vo.AttendanceStatus.EXCUSED.code(), note, evidenceUrl, reason);
    }

    private static LocalDate parseDate(String value) {
        if (value == null || value.isBlank()) {
            return null;
        }
        try {
            return LocalDate.parse(value.substring(0, Math.min(ISO_DATE_LENGTH, value.length())));
        } catch (RuntimeException e) {
            return null;
        }
    }
}
