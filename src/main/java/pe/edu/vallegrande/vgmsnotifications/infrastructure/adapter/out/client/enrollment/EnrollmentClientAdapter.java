package pe.edu.vallegrande.vgmsnotifications.infrastructure.adapter.out.client.enrollment;

import pe.edu.vallegrande.vgmsnotifications.domain.port.out.EnrollmentClientPort;
import pe.edu.vallegrande.vgmsnotifications.domain.vo.StudentEnrollment;
import pe.edu.vallegrande.vgmsnotifications.domain.vo.StudentEnrollmentContext;
import pe.edu.vallegrande.vgmsnotifications.infrastructure.adapter.out.client.enrollment.dto.StudentEnrollmentContextResponse;
import pe.edu.vallegrande.vgmsnotifications.infrastructure.adapter.out.client.enrollment.mapper.StudentEnrollmentContextMapper;
import pe.edu.vallegrande.vgmsnotifications.infrastructure.adapter.out.client.enrollment.dto.EnrollmentResponse;
import pe.edu.vallegrande.vgmsnotifications.infrastructure.adapter.out.client.enrollment.mapper.EnrollmentMapper;
import io.github.resilience4j.circuitbreaker.annotation.CircuitBreaker;
import io.github.resilience4j.retry.annotation.Retry;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;
import org.springframework.web.reactive.function.client.WebClient;
import reactor.core.publisher.Mono;

import java.util.List;
import java.util.UUID;
import pe.edu.vallegrande.vgmsnotifications.infrastructure.config.DependencyClientConfig;

@Component
public class EnrollmentClientAdapter implements EnrollmentClientPort {

    private static final Logger log = LoggerFactory.getLogger(EnrollmentClientAdapter.class);

    private final WebClient webClient;

    private final WebClient contextClient;

    public EnrollmentClientAdapter(WebClient.Builder builder,
            @Value("${services.enrollment-url:http://vg-ms-enrollment:5087}") String enrollmentUrl,
            pe.edu.vallegrande.vgmsnotifications.domain.port.out.ServiceIdentityClientPort identities) {
        this.webClient = DependencyClientConfig.translateErrors(builder.clone()).baseUrl(enrollmentUrl)
                .filter(DependencyClientConfig.relayUserToken())
                .filter(DependencyClientConfig.serviceCredential(identities, "enrollment", false)).build();
        this.contextClient = DependencyClientConfig.translateErrors(builder.clone()).baseUrl(enrollmentUrl)
                .filter(DependencyClientConfig.serviceCredential(identities, "enrollment", true)).build();
    }

    @Override
    @CircuitBreaker(name = "enrollment-service", fallbackMethod = "failList")
    @Retry(name = "enrollment-service")
    public Mono<List<UUID>> getStudentsByGrade(Integer gradeId, Integer yearId) {
        if (gradeId == null || gradeId < 1 || yearId == null || yearId < 1) return Mono.error(new pe.edu.vallegrande.vgmsnotifications.domain.exception.InvalidNotificationException("Identificadores de matrícula inválidos"));
        log.debug("Obteniendo alumnos del grado {} año {}", gradeId, yearId);
        return webClient.get()
                .uri("/api/enrollments/year/{yearId}", yearId)
                .retrieve()
                .bodyToFlux(EnrollmentResponse.class)
                .filter(m -> gradeId.equals(m.gradeId()))
                .<UUID>handle((m, sink) -> {
                    UUID id = EnrollmentMapper.studentId(m);
                    if (id != null) sink.next(id);
                })
                .collectList().onErrorMap(DependencyClientConfig::translate);
    }

    @Override
    @CircuitBreaker(name = "enrollment-service", fallbackMethod = "failList")
    @Retry(name = "enrollment-service")
    public Mono<List<UUID>> getStudentsBySection(Integer gradeId, Integer sectionId, Integer yearId) {
        if (gradeId == null || gradeId < 1 || sectionId == null || sectionId < 1 || yearId == null || yearId < 1) return Mono.error(new pe.edu.vallegrande.vgmsnotifications.domain.exception.InvalidNotificationException("Identificadores de matrícula inválidos"));
        log.debug("Obteniendo alumnos del grado {} sección {} año {}", gradeId, sectionId, yearId);
        return webClient.get()
                .uri("/api/enrollments/grade/{gradeId}/section/{sectionId}/year/{yearId}",
                        gradeId, sectionId, yearId)
                .retrieve()
                .bodyToFlux(EnrollmentResponse.class)
                .<UUID>handle((m, sink) -> {
                    UUID id = EnrollmentMapper.studentId(m);
                    if (id != null) sink.next(id);
                })
                .collectList().onErrorMap(DependencyClientConfig::translate);
    }

    @Override
    @CircuitBreaker(name = "enrollment-service", fallbackMethod = "failProfile")
    @Retry(name = "enrollment-service")
    public Mono<StudentEnrollment> getStudentEnrollment(UUID studentId) {
        if (studentId == null || studentId.equals(new UUID(0, 0))) return Mono.error(new pe.edu.vallegrande.vgmsnotifications.domain.exception.InvalidNotificationException("Identificadores de matrícula inválidos"));
        log.debug("Obteniendo matrícula de un estudiante");
        return webClient.get()
                .uri("/api/enrollments/student/{studentId}", studentId)
                .retrieve()
                .bodyToMono(EnrollmentResponse.class)
                .transform(DependencyClientConfig::requireResponse)
                .map(EnrollmentMapper::toDomain).onErrorMap(DependencyClientConfig::translate);
    }

    @SuppressWarnings("unused")
    private Mono<List<UUID>> failList(Throwable t) {
        log.warn("Enrollment list request failed errorType={}", t.getClass().getSimpleName());
        return Mono.error(DependencyClientConfig.translate(t));
    }

    @Override
    public Mono<List<StudentEnrollmentContext>> getStudentEnrollments(UUID studentId, UUID tenantId) {
        if (studentId == null || studentId.equals(new UUID(0, 0)) || tenantId == null || tenantId.equals(new UUID(0, 0))) return Mono.error(new pe.edu.vallegrande.vgmsnotifications.domain.exception.InvalidNotificationException("Identificadores de matrícula inválidos"));
        return contextClient.get().uri(uri -> uri.path("/api/v1/enrollments/students/{id}/enrollments")
                        .queryParam("tenantId", tenantId).build(studentId))
                .retrieve().bodyToMono(new org.springframework.core.ParameterizedTypeReference<
                        List<StudentEnrollmentContextResponse>>() { })
                .transform(DependencyClientConfig::requireResponse)
                .map(items -> items.stream().map(StudentEnrollmentContextMapper::toDomain).toList())
                .timeout(java.time.Duration.ofSeconds(5)).onErrorMap(DependencyClientConfig::translate);
    }

    @SuppressWarnings("unused")
    private Mono<StudentEnrollment> failProfile(UUID studentId, Throwable t) {
        log.warn("Enrollment lookup failed errorType={}", t.getClass().getSimpleName());
        return Mono.error(DependencyClientConfig.translate(t));
    }
}
