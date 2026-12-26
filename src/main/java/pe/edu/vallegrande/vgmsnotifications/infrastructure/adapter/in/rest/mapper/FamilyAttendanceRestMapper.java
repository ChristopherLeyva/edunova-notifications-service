package pe.edu.vallegrande.vgmsnotifications.infrastructure.adapter.in.rest.mapper;

import pe.edu.vallegrande.vgmsnotifications.domain.model.result.StudentAttendanceResult;
import pe.edu.vallegrande.vgmsnotifications.infrastructure.adapter.in.rest.dto.response.StudentAttendanceResponse;

public final class FamilyAttendanceRestMapper {
    private FamilyAttendanceRestMapper() { }

    public static StudentAttendanceResponse toResponse(StudentAttendanceResult result) {
        return new StudentAttendanceResponse(result.studentId(), result.studentName(), result.startDate(),
                result.endDate(), result.total(), result.present(), result.absent(), result.late(),
                result.lateJustified(), result.justified(), result.attendanceRate());
    }
}
