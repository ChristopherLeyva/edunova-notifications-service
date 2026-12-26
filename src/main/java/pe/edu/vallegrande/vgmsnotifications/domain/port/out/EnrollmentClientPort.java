package pe.edu.vallegrande.vgmsnotifications.domain.port.out;

import reactor.core.publisher.Mono;

import java.util.List;
import pe.edu.vallegrande.vgmsnotifications.domain.vo.StudentEnrollment;
import pe.edu.vallegrande.vgmsnotifications.domain.vo.StudentEnrollmentContext;
import java.util.UUID;

public interface EnrollmentClientPort {
    Mono<List<UUID>> getStudentsByGrade(Integer gradeId, Integer yearId);
    Mono<List<UUID>> getStudentsBySection(Integer gradeId, Integer sectionId, Integer yearId);
    Mono<StudentEnrollment> getStudentEnrollment(UUID studentId);
    Mono<List<StudentEnrollmentContext>> getStudentEnrollments(UUID studentId, UUID tenantId);
}
