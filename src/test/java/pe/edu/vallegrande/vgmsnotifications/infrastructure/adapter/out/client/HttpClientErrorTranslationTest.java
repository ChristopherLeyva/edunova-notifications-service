package pe.edu.vallegrande.vgmsnotifications.infrastructure.adapter.out.client;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import java.io.IOException;
import java.time.Duration;
import java.time.LocalDate;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.stream.Stream;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.MethodSource;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.context.ReactiveSecurityContextHolder;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationToken;
import org.springframework.web.reactive.function.client.ClientResponse;
import org.springframework.web.reactive.function.client.WebClient;
import org.springframework.web.reactive.function.client.WebClientRequestException;
import pe.edu.vallegrande.vgmsnotifications.domain.exception.DependencyFailureException;
import pe.edu.vallegrande.vgmsnotifications.domain.exception.DependencyUnavailableException;
import pe.edu.vallegrande.vgmsnotifications.domain.port.out.CallerClientPort;
import pe.edu.vallegrande.vgmsnotifications.infrastructure.adapter.out.client.academic.AcademicClientAdapter;
import pe.edu.vallegrande.vgmsnotifications.infrastructure.adapter.out.client.attendance.AttendanceClientAdapter;
import pe.edu.vallegrande.vgmsnotifications.infrastructure.adapter.out.client.enrollment.EnrollmentClientAdapter;
import pe.edu.vallegrande.vgmsnotifications.infrastructure.adapter.out.client.institution.InstitutionClientAdapter;
import pe.edu.vallegrande.vgmsnotifications.infrastructure.adapter.out.client.user.UserClientAdapter;
import reactor.core.publisher.Mono;
import reactor.test.StepVerifier;

class HttpClientErrorTranslationTest {
    private static final String[] OPERATIONS = {
            "user.guardians", "user.parents", "user.profile", "user.authorization", "user.children",
            "user.staff", "user.verify", "user.contact", "user.directory", "user.links", "user.family",
            "enrollment.grade", "enrollment.section", "enrollment.student", "enrollment.context",
            "attendance.record", "attendance.absences", "attendance.summary", "attendance.justify", "attendance.upload",
            "academic.catalog", "institution.profile"
    };

    static Stream<Arguments> failures() {
        return Stream.of(OPERATIONS).flatMap(operation -> Stream.of("forbidden", "unavailable", "connection")
                .map(failure -> Arguments.of(operation, failure)));
    }

    @ParameterizedTest(name = "{0}: {1}")
    @MethodSource("failures")
    void everyHttpOperationTranslatesRemoteFailures(String operation, String failure) {
        var requests = new AtomicInteger();
        var builder = WebClient.builder().exchangeFunction(request -> {
            requests.incrementAndGet();
            if (failure.equals("connection")) {
                return Mono.error(new WebClientRequestException(new IOException("private remote topology"),
                        request.method(), request.url(), new HttpHeaders()));
            }
            var status = failure.equals("forbidden") ? HttpStatus.FORBIDDEN : HttpStatus.SERVICE_UNAVAILABLE;
            return Mono.just(ClientResponse.create(status).body("private remote topology").build());
        });
        UUID actorId = UUID.randomUUID();
        UUID tenantId = UUID.randomUUID();
        var caller = mock(CallerClientPort.class);
        when(caller.resolveWithTenant()).thenReturn(Mono.just(new CallerClientPort.Caller(actorId, "PARENT", tenantId.toString())));
        var user = new UserClientAdapter(builder, "https://user.example.test", pe.edu.vallegrande.vgmsnotifications.infrastructure.adapter.out.client.ServiceIdentityFixture.configured());
        var enrollment = new EnrollmentClientAdapter(builder, "https://enrollment.example.test", pe.edu.vallegrande.vgmsnotifications.infrastructure.adapter.out.client.ServiceIdentityFixture.configured());
        var attendance = new AttendanceClientAdapter(builder, "https://attendance.example.test", "fixture");
        var academic = new AcademicClientAdapter(builder, "https://academic.example.test", "fixture".repeat(8));
        var institution = new InstitutionClientAdapter(builder, "https://institution.example.test", pe.edu.vallegrande.vgmsnotifications.infrastructure.adapter.out.client.ServiceIdentityFixture.configured());
        var jwt = Jwt.withTokenValue("fixture").header("alg", "RS256").subject(actorId.toString()).build();
        Mono<?> response = switch (operation) {
            case "user.guardians" -> user.getStudentGuardians(actorId);
            case "user.parents" -> user.getAllParents();
            case "user.profile" -> user.getUser(actorId);
            case "user.authorization" -> user.getUserForAuthorization(actorId);
            case "user.children" -> user.getParentChildren(actorId);
            case "user.staff" -> user.getManagementStaff();
            case "user.verify" -> user.verifyParent("12345678", "912345678");
            case "user.contact" -> user.getConversationContact(actorId);
            case "user.directory" -> user.getConversationDirectoryUsers();
            case "user.links" -> user.getConversationDirectoryLinks();
            case "user.family" -> user.getConversationChildren(actorId);
            case "enrollment.grade" -> enrollment.getStudentsByGrade(1, 1);
            case "enrollment.section" -> enrollment.getStudentsBySection(1, 1, 1);
            case "enrollment.student" -> enrollment.getStudentEnrollment(actorId);
            case "enrollment.context" -> enrollment.getStudentEnrollments(actorId, tenantId);
            case "attendance.record" -> attendance.getAttendance(1L, actorId, "PARENT", tenantId.toString());
            case "attendance.absences" -> attendance.getAbsencesByStudent(actorId.toString(), actorId, "PARENT", tenantId.toString());
            case "attendance.summary" -> attendance.getStudentSummary(actorId, LocalDate.of(2026, 1, 1), LocalDate.of(2026, 1, 2), actorId, "PARENT", tenantId.toString());
            case "attendance.justify" -> attendance.justify(1L, "note", "https://example.test/evidence", "reason", actorId, "PARENT", tenantId.toString());
            case "attendance.upload" -> attendance.uploadEvidence("evidence.pdf", "application/pdf", new byte[]{1}, actorId, "PARENT", tenantId.toString());
            case "academic.catalog" -> academic.getCatalog(tenantId);
            case "institution.profile" -> institution.getInstitution(tenantId);
            default -> throw new IllegalArgumentException(operation);
        };
        StepVerifier.create(response.contextWrite(ReactiveSecurityContextHolder.withAuthentication(new JwtAuthenticationToken(jwt, java.util.List.of()))))
                .expectErrorSatisfies(error -> {
                    assertThat(error).isInstanceOf(failure.equals("forbidden")
                            ? DependencyFailureException.class : DependencyUnavailableException.class);
                    assertThat(error.getMessage()).doesNotContain("private", ".example.test");
                    assertThat(error.getCause()).isNotNull();
                }).verify(Duration.ofSeconds(2));
        assertThat(requests.get()).isEqualTo(1);
    }
}
