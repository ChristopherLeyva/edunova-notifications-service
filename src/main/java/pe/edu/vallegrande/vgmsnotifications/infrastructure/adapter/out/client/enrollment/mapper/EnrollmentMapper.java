package pe.edu.vallegrande.vgmsnotifications.infrastructure.adapter.out.client.enrollment.mapper;

import java.util.UUID;
import pe.edu.vallegrande.vgmsnotifications.domain.vo.StudentEnrollment;
import pe.edu.vallegrande.vgmsnotifications.infrastructure.adapter.out.client.enrollment.dto.EnrollmentResponse;

public final class EnrollmentMapper {

    private EnrollmentMapper() {
    }

    public static UUID studentId(EnrollmentResponse response) {
        if (response.studentId() == null) {
            return null;
        }
        try {
            return UUID.fromString(response.studentId());
        } catch (IllegalArgumentException e) {
            return null;
        }
    }

    public static StudentEnrollment toDomain(EnrollmentResponse response) {
        return new StudentEnrollment(studentId(response), response.gradeId(),
                response.sectionId(), response.yearId());
    }
}
