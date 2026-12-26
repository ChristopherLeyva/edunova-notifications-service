package pe.edu.vallegrande.vgmsnotifications.infrastructure.adapter.out.client.attendance;

import okhttp3.mockwebserver.MockResponse;
import okhttp3.mockwebserver.MockWebServer;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.web.reactive.function.client.WebClient;
import pe.edu.vallegrande.vgmsnotifications.domain.exception.DependencyUnavailableException;
import reactor.test.StepVerifier;

import java.io.IOException;
import java.util.List;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;

class AttendanceClientAdapterTest {

    private MockWebServer server;
    private AttendanceClientAdapter client;
    private final UUID parent = UUID.randomUUID();

    @BeforeEach
    void setUp() {
        server = new MockWebServer();
        client = new AttendanceClientAdapter(WebClient.builder(), server.url("/").toString(), "test-internal-secret");
    }

    @AfterEach
    void close() throws IOException {
        server.shutdown();
    }

    @Test
    void mobileDelegationWithoutInternalCredentialFailsBeforeNetworkExchange() {
        var unconfigured = new AttendanceClientAdapter(WebClient.builder().exchangeFunction(request ->
                reactor.core.publisher.Mono.error(new AssertionError("Must not reach receiver"))), "http://attendance.invalid", "");
        var jwt = org.springframework.security.oauth2.jwt.Jwt.withTokenValue("mobile-credential")
                .header("alg", "HS256").subject(parent.toString()).claim("scope", "mobile").build();
        var authentication = new org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationToken(
                jwt, List.of(new org.springframework.security.core.authority.SimpleGrantedAuthority("ROLE_PARENT")));
        StepVerifier.create(unconfigured.getAbsencesByStudent(UUID.randomUUID().toString(), parent, "PARENT", UUID.randomUUID().toString())
                .contextWrite(org.springframework.security.core.context.ReactiveSecurityContextHolder.withAuthentication(authentication)))
                .expectError(DependencyUnavailableException.class).verify();
    }

    @Test
    void forwardsMobileBearerOnlyWithTheInternalDelegationCredential() throws Exception {
        server.enqueue(new MockResponse().addHeader("Content-Type", "application/json").setBody("[]"));
        var jwt = org.springframework.security.oauth2.jwt.Jwt.withTokenValue("mobile-credential")
                .header("alg", "HS256").subject(parent.toString()).claim("scope", "mobile").build();
        var authentication = new org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationToken(
                jwt, List.of(new org.springframework.security.core.authority.SimpleGrantedAuthority("ROLE_PARENT")));
        StepVerifier.create(client.getAbsencesByStudent(UUID.randomUUID().toString(), parent, "PARENT", UUID.randomUUID().toString())
                .contextWrite(org.springframework.security.core.context.ReactiveSecurityContextHolder.withAuthentication(authentication)))
                .expectNext(List.of()).verifyComplete();
        var request = server.takeRequest();
        assertThat(request.getHeader("Authorization")).isEqualTo("Bearer mobile-credential");
        assertThat(request.getHeader("X-Mobile-Delegation")).isEqualTo("notifications");
        assertThat(request.getHeader("X-Internal-Secret")).isEqualTo("test-internal-secret");
    }

    @Test
    void unavailableAttendanceCannotBeReportedAsNoAbsences() throws Exception {
        server.enqueue(new MockResponse().setResponseCode(503)
                .setBody("postgres://internal/private-schema"));

        StepVerifier.create(client.getAbsencesByStudent(UUID.randomUUID().toString(), parent,
                        "PARENT", UUID.randomUUID().toString()).contextWrite(org.springframework.security.core.context.ReactiveSecurityContextHolder.withAuthentication(parentAuthentication())))
                .expectErrorSatisfies(error -> {
                    assertThat(error).isInstanceOf(DependencyUnavailableException.class);
                    assertThat(error.getMessage()).doesNotContain("postgres", "private-schema");
                }).verify();
        assertThat(server.takeRequest().getHeader("X-Internal-Secret")).isNull();
    }

    @Test
    void anActualEmptyAbsenceListIsStillAValidResponse() {
        server.enqueue(new MockResponse().addHeader("Content-Type", "application/json").setBody("[]"));

        StepVerifier.create(client.getAbsencesByStudent(UUID.randomUUID().toString(), parent,
                        "PARENT", UUID.randomUUID().toString()).contextWrite(org.springframework.security.core.context.ReactiveSecurityContextHolder.withAuthentication(parentAuthentication())))
                .expectNext(List.of()).verifyComplete();
    }

    @Test
    void familySummaryUsesVerifiedBearerAndExplicitPeriod() throws Exception {
        UUID child = UUID.randomUUID(), school = UUID.randomUUID();
        server.enqueue(new MockResponse().addHeader("Content-Type", "application/json").setBody("""
                {"estudianteId":"%s","estudianteNombre":"María Pérez","startDate":"2026-01-01","endDate":"2026-10-25",
                 "total":10,"present":6,"absent":2,"late":1,"lateJustified":0,"justified":1,"attendanceRate":80}
                """.formatted(child)));
        StepVerifier.create(client.getStudentSummary(child, java.time.LocalDate.of(2026, 1, 1),
                        java.time.LocalDate.of(2026, 10, 25), parent, "PARENT", school.toString()).contextWrite(org.springframework.security.core.context.ReactiveSecurityContextHolder.withAuthentication(parentAuthentication())))
                .assertNext(summary -> {
                    assertThat(summary.studentId()).isEqualTo(child);
                    assertThat(summary.absent()).isEqualTo(2);
                    assertThat(summary.late()).isEqualTo(1);
                }).verifyComplete();
        var request = server.takeRequest();
        assertThat(request.getHeader("Authorization")).isEqualTo("Bearer verified-test-token");
        assertThat(request.getHeader("X-User-Id")).isNull();
        assertThat(request.getHeader("X-User-Role")).isNull();
        assertThat(request.getHeader("X-Tenant-Id")).isNull();
        assertThat(request.getPath()).contains("/api/attendance/student/" + child + "/summary", "startDate=2026-01-01", "endDate=2026-10-25");
    }

    @Test
    void missingAttendanceKeepsTheNotFoundContract() {
        server.enqueue(new MockResponse().setResponseCode(404));

        StepVerifier.create(client.getAttendance(77L, parent, "PARENT", UUID.randomUUID().toString()).contextWrite(org.springframework.security.core.context.ReactiveSecurityContextHolder.withAuthentication(parentAuthentication())))
                .verifyComplete();
    }
    @Test
    void oidcRequestForwardsOnlyItsVerifiedBearerToken() throws Exception {
        server.enqueue(new MockResponse().addHeader("Content-Type", "application/json").setBody("[]"));
        var jwt = org.springframework.security.oauth2.jwt.Jwt.withTokenValue("verified-test-token")
                .header("alg", "RS256").subject(parent.toString()).build();
        var authentication = new org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationToken(jwt,
                        List.of(new org.springframework.security.core.authority.SimpleGrantedAuthority("ROLE_PARENT")));
        StepVerifier.create(client.getAbsencesByStudent(UUID.randomUUID().toString(), parent, "PARENT",
                        UUID.randomUUID().toString()).contextWrite(
                        org.springframework.security.core.context.ReactiveSecurityContextHolder.withAuthentication(authentication)))
                .expectNext(List.of()).verifyComplete();
        var request = server.takeRequest();
        assertThat(request.getHeader("Authorization")).isEqualTo("Bearer verified-test-token");
        assertThat(request.getHeader("X-Internal-Secret")).isNull();
        assertThat(request.getHeader("X-User-Id")).isNull();
        assertThat(request.getHeader("X-User-Role")).isNull();
        assertThat(request.getHeader("X-Tenant-Id")).isNull();
    }

    @Test
    void missingInternalCredentialFailsBeforeSendingIdentityHeaders() {
        var unconfigured = new AttendanceClientAdapter(WebClient.builder(), server.url("/").toString(), "");
        StepVerifier.create(unconfigured.getAbsencesByStudent(UUID.randomUUID().toString(), parent,
                "PARENT", UUID.randomUUID().toString())).expectError(DependencyUnavailableException.class).verify();
        assertThat(server.getRequestCount()).isZero();
    }
    @Test
    void sharedSecretAndActorHeadersAloneNeverReachAttendance() {
        StepVerifier.create(client.getAbsencesByStudent(UUID.randomUUID().toString(), parent,
                "PARENT", UUID.randomUUID().toString()))
                .expectError(DependencyUnavailableException.class).verify();
        assertThat(server.getRequestCount()).isZero();
    }

    @Test
    void unauthenticatedTokenNeverReachesAttendance() {
        var authentication = parentAuthentication();
        authentication.setAuthenticated(false);
        StepVerifier.create(client.getAbsencesByStudent(UUID.randomUUID().toString(), parent,
                "PARENT", UUID.randomUUID().toString()).contextWrite(
                        org.springframework.security.core.context.ReactiveSecurityContextHolder.withAuthentication(authentication)))
                .expectError(DependencyUnavailableException.class).verify();
        assertThat(server.getRequestCount()).isZero();
    }

    private org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationToken parentAuthentication() {
        var jwt = org.springframework.security.oauth2.jwt.Jwt.withTokenValue("verified-test-token")
                .header("alg", "RS256").subject(parent.toString()).build();
        return new org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationToken(jwt,
                List.of(new org.springframework.security.core.authority.SimpleGrantedAuthority("ROLE_PARENT")));
    }

}
