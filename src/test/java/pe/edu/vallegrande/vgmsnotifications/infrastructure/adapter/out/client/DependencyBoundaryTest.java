package pe.edu.vallegrande.vgmsnotifications.infrastructure.adapter.out.client;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.*;

import java.net.URI;
import java.time.Duration;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;
import org.springframework.http.HttpHeaders;
import org.springframework.web.reactive.function.client.ClientResponse;
import org.springframework.web.reactive.function.client.WebClient;
import org.springframework.web.reactive.function.client.WebClientRequestException;
import pe.edu.vallegrande.vgmsnotifications.domain.exception.DependencyFailureException;
import pe.edu.vallegrande.vgmsnotifications.domain.exception.DependencyUnavailableException;
import pe.edu.vallegrande.vgmsnotifications.domain.port.out.CallerClientPort;
import pe.edu.vallegrande.vgmsnotifications.infrastructure.adapter.out.client.user.UserClientAdapter;
import pe.edu.vallegrande.vgmsnotifications.infrastructure.adapter.out.client.enrollment.EnrollmentClientAdapter;
import pe.edu.vallegrande.vgmsnotifications.infrastructure.adapter.out.client.attendance.AttendanceClientAdapter;
import reactor.core.publisher.Mono;
import reactor.test.StepVerifier;

class DependencyBoundaryTest {
    private CallerClientPort caller() {
        var caller = mock(CallerClientPort.class);
        when(caller.resolveWithTenant()).thenReturn(Mono.just(new CallerClientPort.Caller(
                UUID.randomUUID(), "DIRECTOR", UUID.randomUUID().toString())));
        return caller;
    }

    @Test
    void missingUserCredentialPreventsOutboundRequests() {
        var builder = WebClient.builder().exchangeFunction(request ->
                Mono.error(new AssertionError("Unexpected outbound request")));
        var client = new UserClientAdapter(builder, "http://user.example.test", pe.edu.vallegrande.vgmsnotifications.infrastructure.adapter.out.client.ServiceIdentityFixture.unavailable());
        StepVerifier.create(client.getUserForAuthorization(UUID.randomUUID()))
                .expectError(DependencyUnavailableException.class).verify();
        StepVerifier.create(client.getAllParents())
                .expectError(DependencyUnavailableException.class).verify();
    }

    @Test
    void userServerFailureIsTypedAndDoesNotExposeTheRemoteBody() {
        var builder = WebClient.builder().exchangeFunction(request -> Mono.just(
                ClientResponse.create(HttpStatus.SERVICE_UNAVAILABLE).body("postgres://internal/private-table").build()));
        var client = new UserClientAdapter(builder, "http://user.example.test", pe.edu.vallegrande.vgmsnotifications.infrastructure.adapter.out.client.ServiceIdentityFixture.configured());
        StepVerifier.create(client.getUserForAuthorization(UUID.randomUUID()))
                .expectErrorSatisfies(error -> {
                    assertThat(error).isInstanceOf(DependencyUnavailableException.class);
                    assertThat(error.getMessage()).doesNotContain("postgres", "private-table");
                    assertThat(error.getCause()).isInstanceOf(
                            pe.edu.vallegrande.vgmsnotifications.infrastructure.exception.custom.RemoteClientException.class);
                }).verify();
    }

    @Test
    void enrollmentClientFailureDoesNotEscapeAsWebClientResponseException() {
        var builder = WebClient.builder().exchangeFunction(request -> Mono.just(
                ClientResponse.create(HttpStatus.FORBIDDEN).body("Internal authorization details").build()));
        var client = new EnrollmentClientAdapter(builder, "http://enrollment.example.test", pe.edu.vallegrande.vgmsnotifications.infrastructure.adapter.out.client.ServiceIdentityFixture.configured());
        StepVerifier.create(client.getStudentEnrollment(UUID.randomUUID()))
                .expectError(DependencyFailureException.class).verify();
    }

    @Test
    void connectionFailureDoesNotLeakTheRequestUrl() {
        var builder = WebClient.builder().exchangeFunction(request -> Mono.error(
                new WebClientRequestException(new java.io.IOException("private topology"), request.method(),
                        URI.create("http://internal/private"), new HttpHeaders())));
        var client = new UserClientAdapter(builder, "http://user.example.test", pe.edu.vallegrande.vgmsnotifications.infrastructure.adapter.out.client.ServiceIdentityFixture.configured());
        StepVerifier.create(client.getUserForAuthorization(UUID.randomUUID()))
                .expectErrorSatisfies(error -> {
                    assertThat(error).isInstanceOf(DependencyUnavailableException.class);
                    assertThat(error.getMessage()).doesNotContain("internal", "private");
                }).verify();
    }

    @Test
    void emptyUserEnvelopeIsAnInvalidProviderResponseNotAnEmptyParentList() {
        var builder = WebClient.builder().exchangeFunction(request -> Mono.just(
                ClientResponse.create(HttpStatus.OK).build()));
        var client = new UserClientAdapter(builder, "http://user.example.test", pe.edu.vallegrande.vgmsnotifications.infrastructure.adapter.out.client.ServiceIdentityFixture.configured());
        StepVerifier.create(client.getAllParents()).expectError(DependencyFailureException.class).verify();
    }

    @Test
    void unavailableUserServiceIsNotConfusedWithAnUnregisteredParent() {
        var builder = WebClient.builder().exchangeFunction(request -> Mono.just(
                ClientResponse.create(HttpStatus.SERVICE_UNAVAILABLE).build()));
        var client = new UserClientAdapter(builder, "http://user.example.test", pe.edu.vallegrande.vgmsnotifications.infrastructure.adapter.out.client.ServiceIdentityFixture.configured());
        StepVerifier.create(client.verifyParent("12345678", "999888777"))
                .expectError(DependencyUnavailableException.class).verify();
    }

    @Test
    void authorizationLookupTimeoutIsTranslatedAsUnavailable() {
        var builder = WebClient.builder().exchangeFunction(request -> Mono.never());
        var client = new UserClientAdapter(builder, "http://user.example.test", pe.edu.vallegrande.vgmsnotifications.infrastructure.adapter.out.client.ServiceIdentityFixture.configured());
        StepVerifier.withVirtualTime(() -> client.getUserForAuthorization(UUID.randomUUID()))
                 .thenAwait(Duration.ofSeconds(11)).expectError(DependencyUnavailableException.class).verify();
    }

    @Test
    void emptyEnrollmentProfileIsAnInvalidProviderResponse() {
        var builder = WebClient.builder().exchangeFunction(request -> Mono.just(
                ClientResponse.create(HttpStatus.OK).build()));
        var client = new EnrollmentClientAdapter(builder, "http://enrollment.example.test", pe.edu.vallegrande.vgmsnotifications.infrastructure.adapter.out.client.ServiceIdentityFixture.configured());
        StepVerifier.create(client.getStudentEnrollment(UUID.randomUUID()))
                .expectError(DependencyFailureException.class).verify();
    }

    @Test
    void emptyAttendanceRecordIsNotConfusedWithNotFound() {
        var builder = WebClient.builder().exchangeFunction(request -> Mono.just(
                ClientResponse.create(HttpStatus.OK).build()));
        var client = new AttendanceClientAdapter(builder, "http://attendance.example.test", "test-only");
        StepVerifier.create(authenticatedAttendance(client.getAttendance(1L, UUID.randomUUID(), "PARENT", null)))
                .expectError(DependencyFailureException.class).verify();
    }

    @Test
    void attendanceNotFoundRemainsAnExpectedAbsence() {
        var builder = WebClient.builder().exchangeFunction(request -> Mono.just(
                ClientResponse.create(HttpStatus.NOT_FOUND).build()));
        var client = new AttendanceClientAdapter(builder, "http://attendance.example.test", "test-only");
        StepVerifier.create(authenticatedAttendance(client.getAttendance(1L, UUID.randomUUID(), "PARENT", null)))
                .verifyComplete();
    }

    @Test
    void emptyEvidenceResponseDoesNotPretendTheUploadSucceeded() {
        var builder = WebClient.builder().exchangeFunction(request -> Mono.just(
                ClientResponse.create(HttpStatus.OK).build()));
        var client = new AttendanceClientAdapter(builder, "http://attendance.example.test", "test-only");
        StepVerifier.create(authenticatedAttendance(client.uploadEvidence("evidence.pdf", "application/pdf", new byte[]{1},
                        UUID.randomUUID(), "PARENT", null)))
                .expectError(DependencyFailureException.class).verify();
    }
    @Test
    void missingInstitutionCredentialPreventsOutboundRequests() {
        var builder = WebClient.builder().exchangeFunction(request ->
                Mono.error(new AssertionError("Unexpected unauthenticated outbound request")));
        var client = new pe.edu.vallegrande.vgmsnotifications.infrastructure.adapter.out.client.institution.InstitutionClientAdapter(builder, "http://institution.example.test", pe.edu.vallegrande.vgmsnotifications.infrastructure.adapter.out.client.ServiceIdentityFixture.unavailable());
        StepVerifier.create(client.getInstitution(UUID.randomUUID()))
                .expectError(DependencyUnavailableException.class).verify();
    }
    @Test
    void verifiedUserBearerDoesNotRequireASecondInternalCredential() {
        String token = UUID.randomUUID().toString();
        var jwt = org.springframework.security.oauth2.jwt.Jwt.withTokenValue(token)
                .header("alg", "RS256").subject(UUID.randomUUID().toString()).build();
        var authentication = new org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationToken(
                jwt, java.util.List.of());
        var calls = new java.util.concurrent.atomic.AtomicInteger();
        var builder = WebClient.builder().exchangeFunction(request -> {
            calls.incrementAndGet();
            assertThat(request.headers().getFirst("Authorization")).isEqualTo("Bearer " + token);
            assertThat(request.headers().getFirst("X-Internal-Secret")).isNull();
            assertThat(request.headers().getFirst("X-User-Role")).isNull();
            return Mono.just(ClientResponse.create(HttpStatus.SERVICE_UNAVAILABLE).build());
        });
        var user = new UserClientAdapter(builder, "http://user.example.test", pe.edu.vallegrande.vgmsnotifications.infrastructure.adapter.out.client.ServiceIdentityFixture.unavailable());
        var enrollment = new EnrollmentClientAdapter(builder, "http://enrollment.example.test", pe.edu.vallegrande.vgmsnotifications.infrastructure.adapter.out.client.ServiceIdentityFixture.unavailable());
        StepVerifier.create(user.getUserForAuthorization(UUID.randomUUID()).contextWrite(
                org.springframework.security.core.context.ReactiveSecurityContextHolder.withAuthentication(authentication)))
                .expectError(DependencyUnavailableException.class).verify();
        StepVerifier.create(enrollment.getStudentEnrollment(UUID.randomUUID()).contextWrite(
                org.springframework.security.core.context.ReactiveSecurityContextHolder.withAuthentication(authentication)))
                .expectError(DependencyUnavailableException.class).verify();
        assertThat(calls.get()).isEqualTo(2);
    }

    @org.junit.jupiter.params.ParameterizedTest
    @org.junit.jupiter.params.provider.ValueSource(strings = {"grade", "section", "student", "context"})
    void everyEnrollmentOperationRequiresTheSharedCredentialFilter(String operation) {
        var calls = new java.util.concurrent.atomic.AtomicInteger();
        var builder = WebClient.builder().exchangeFunction(request -> {
            calls.incrementAndGet();
            return Mono.error(new AssertionError("Unexpected unauthenticated request"));
        });
        var client = new EnrollmentClientAdapter(builder, "http://enrollment.example.test", pe.edu.vallegrande.vgmsnotifications.infrastructure.adapter.out.client.ServiceIdentityFixture.unavailable());
        Mono<?> result = switch (operation) {
            case "grade" -> client.getStudentsByGrade(1, 1);
            case "section" -> client.getStudentsBySection(1, 1, 1);
            case "student" -> client.getStudentEnrollment(UUID.randomUUID());
            default -> client.getStudentEnrollments(UUID.randomUUID(), UUID.randomUUID());
        };
        StepVerifier.create(result).expectError(DependencyUnavailableException.class).verify();
        assertThat(calls.get()).isZero();
    }

    private <T> Mono<T> authenticatedAttendance(Mono<T> response) {
        var jwt = org.springframework.security.oauth2.jwt.Jwt.withTokenValue("verified-boundary-token")
                .header("alg", "RS256").subject(UUID.randomUUID().toString()).build();
        var authentication = new org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationToken(
                jwt, java.util.List.of(new org.springframework.security.core.authority.SimpleGrantedAuthority("ROLE_PARENT")));
        return response.contextWrite(org.springframework.security.core.context.ReactiveSecurityContextHolder.withAuthentication(authentication));
    }

}
