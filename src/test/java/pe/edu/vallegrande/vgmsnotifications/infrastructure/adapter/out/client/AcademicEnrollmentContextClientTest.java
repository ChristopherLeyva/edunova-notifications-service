package pe.edu.vallegrande.vgmsnotifications.infrastructure.adapter.out.client;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.*;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;
import org.springframework.web.reactive.function.client.ClientResponse;
import org.springframework.web.reactive.function.client.WebClient;
import pe.edu.vallegrande.vgmsnotifications.domain.exception.DependencyFailureException;
import pe.edu.vallegrande.vgmsnotifications.domain.port.out.CallerClientPort;
import pe.edu.vallegrande.vgmsnotifications.infrastructure.adapter.out.client.academic.AcademicClientAdapter;
import pe.edu.vallegrande.vgmsnotifications.infrastructure.adapter.out.client.enrollment.EnrollmentClientAdapter;
import reactor.core.publisher.Mono;
import reactor.test.StepVerifier;

/** Provider wire-shape regressions, prepared without contacting running services. */
class AcademicEnrollmentContextClientTest {
    private final UUID school = UUID.randomUUID(), student = UUID.randomUUID();

    @Test
    void rejectsEmptyOrShortAcademicCredentialBeforeStartingClient() {
        for (String secret : java.util.List.of("", "short", " ".repeat(32))) {
            org.assertj.core.api.Assertions.assertThatThrownBy(() ->
                    new AcademicClientAdapter(org.springframework.web.reactive.function.client.WebClient.builder(),
                            "http://academic.example.test", secret))
                    .isInstanceOf(IllegalStateException.class)
                    .hasMessageContaining("ACADEMIC_NOTIFICATIONS_CONTEXT_SECRET");
        }
    }

    @Test
    void enrollmentUsesVersionedListAndSpanishInstitutionPropertyWithExplicitTenant() {
        var caller = mock(CallerClientPort.class);
        when(caller.resolveWithTenant()).thenReturn(Mono.just(new CallerClientPort.Caller(student, "PARENT", school.toString())));
        var builder = WebClient.builder().exchangeFunction(request -> {
            assertThat(request.url().getPath()).isEqualTo("/api/v1/internal/notifications/enrollments/students/" + student + "/enrollments");
            assertThat(request.url().getQuery()).isEqualTo("tenantId=" + school);
            assertThat(request.headers().getFirst("Authorization")).isEqualTo("Bearer test-service-token");
            assertThat(request.headers()).doesNotContainKeys("X-User-Id", "X-User-Role", "X-Tenant-Id", "X-Internal-Secret");
            String body = """
                    [{"studentId":"%s","institucionId":"%s","academicYearId":1,
                      "gradeId":2,"sectionId":3,"isActive":true}]
                    """.formatted(student, school);
            return Mono.just(ClientResponse.create(HttpStatus.OK).header("Content-Type", "application/json").body(body).build());
        });
        var client = new EnrollmentClientAdapter(builder, "http://enrollment.example.test", pe.edu.vallegrande.vgmsnotifications.infrastructure.adapter.out.client.ServiceIdentityFixture.configured());
        StepVerifier.create(client.getStudentEnrollments(student, school)).assertNext(values -> {
            assertThat(values).hasSize(1);
            assertThat(values.get(0).tenantId()).isEqualTo(school);
            assertThat(values.get(0).studentId()).isEqualTo(student);
            assertThat(values.get(0).active()).isTrue();
        }).verifyComplete();
    }

    @Test
    void academicCatalogDecodesNamedParentRelationsAndDates() {
        var builder = WebClient.builder().exchangeFunction(request -> {
            assertThat(request.url().getPath()).isEqualTo("/internal/api/v1/academic/context");
            assertThat(request.url().getQuery()).isEqualTo("tenantId=" + school);
            assertThat(request.headers().getFirst("X-Lifecycle-Time")).isNotBlank();
            assertThat(request.headers().getFirst("X-Lifecycle-Signature")).matches("[0-9a-f]{64}");
            String body = """
                    {"tenantId":"%s","years":[{"id":1,"name":"2026","startDate":"2026-01-01",
                      "endDate":"2026-12-31","active":true}],
                     "grades":[{"id":2,"academicYearId":1,"name":"Tercero","active":true}],
                     "sections":[{"id":3,"gradeId":2,"name":"A","active":true}]}
                    """.formatted(school);
            return Mono.just(ClientResponse.create(HttpStatus.OK).header("Content-Type", "application/json").body(body).build());
        });
        var client = new AcademicClientAdapter(builder, "http://academic.example.test", UUID.randomUUID().toString());
        StepVerifier.create(client.getCatalog(school)).assertNext(catalog -> {
            assertThat(catalog.tenantId()).isEqualTo(school);
            assertThat(catalog.years().get(0).startDate()).hasToString("2026-01-01");
            assertThat(catalog.grades().get(0).academicYearId()).isEqualTo(1);
            assertThat(catalog.sections().get(0).gradeId()).isEqualTo(2);
        }).verifyComplete();
    }

    @Test
    void academicCatalogCannotSubstituteAnotherInstitution() {
        var builder = WebClient.builder().exchangeFunction(request -> Mono.just(ClientResponse.create(HttpStatus.OK)
                .header("Content-Type", "application/json").body("{\"tenantId\":\"" + UUID.randomUUID()
                        + "\",\"years\":[],\"grades\":[],\"sections\":[]}").build()));
        var client = new AcademicClientAdapter(builder, "http://academic.example.test", UUID.randomUUID().toString());
        StepVerifier.create(client.getCatalog(school)).expectError(DependencyFailureException.class).verify();
    }
}
