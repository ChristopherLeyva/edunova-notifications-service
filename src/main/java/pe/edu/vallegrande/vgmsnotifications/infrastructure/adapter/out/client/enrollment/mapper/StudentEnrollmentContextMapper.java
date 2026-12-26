package pe.edu.vallegrande.vgmsnotifications.infrastructure.adapter.out.client.enrollment.mapper;

import pe.edu.vallegrande.vgmsnotifications.domain.vo.StudentEnrollmentContext;
import pe.edu.vallegrande.vgmsnotifications.infrastructure.adapter.out.client.enrollment.dto.StudentEnrollmentContextResponse;

public final class StudentEnrollmentContextMapper {
    private StudentEnrollmentContextMapper() { }
    public static StudentEnrollmentContext toDomain(StudentEnrollmentContextResponse value) {
        return new StudentEnrollmentContext(value.studentId(), value.institutionId(), value.academicYearId(),
                value.gradeId(), value.sectionId(), Boolean.TRUE.equals(value.isActive()));
    }
}
