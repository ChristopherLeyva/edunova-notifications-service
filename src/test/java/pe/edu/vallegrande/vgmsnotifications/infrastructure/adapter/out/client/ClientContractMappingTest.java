package pe.edu.vallegrande.vgmsnotifications.infrastructure.adapter.out.client;

import static org.assertj.core.api.Assertions.assertThat;

import com.fasterxml.jackson.databind.DeserializationFeature;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.time.LocalDate;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import pe.edu.vallegrande.vgmsnotifications.infrastructure.adapter.out.client.attendance.dto.AttendanceResponse;
import pe.edu.vallegrande.vgmsnotifications.infrastructure.adapter.out.client.attendance.mapper.AttendanceMapper;
import pe.edu.vallegrande.vgmsnotifications.infrastructure.adapter.out.client.enrollment.dto.EnrollmentResponse;
import pe.edu.vallegrande.vgmsnotifications.infrastructure.adapter.out.client.enrollment.mapper.EnrollmentMapper;
import pe.edu.vallegrande.vgmsnotifications.infrastructure.adapter.out.client.user.dto.UserResponse;
import pe.edu.vallegrande.vgmsnotifications.infrastructure.adapter.out.client.user.mapper.UserMapper;

class ClientContractMappingTest {

    private final ObjectMapper json = new ObjectMapper()
            .configure(DeserializationFeature.FAIL_ON_UNKNOWN_PROPERTIES, false);

    @Test
    void verifiedUserTokenReplacesUntrustedIdentityHeadersOnOutgoingRequests() {
        var jwt = org.springframework.security.oauth2.jwt.Jwt.withTokenValue("verified-test-token")
                .header("alg", "RS256").subject("verified-user").claim("scope", "openid").build();
        var authentication = new org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationToken(jwt, java.util.List.of());
        var request = org.springframework.web.reactive.function.client.ClientRequest.create(
                org.springframework.http.HttpMethod.GET, java.net.URI.create("https://example.invalid/users"))
                .header("X-User-Id", "forged-user")
                .header("X-User-Role", "ADMIN")
                .header("X-Tenant-Id", "forged-institution")
                .header("X-Internal-Secret", "test-only")
                .build();
        var forwarded = new java.util.concurrent.atomic.AtomicReference<
                org.springframework.web.reactive.function.client.ClientRequest>();
        var operation = pe.edu.vallegrande.vgmsnotifications.infrastructure.config.DependencyClientConfig
                .relayUserToken().filter(request, outgoing -> {
                    forwarded.set(outgoing);
                    return reactor.core.publisher.Mono.just(
                            org.springframework.web.reactive.function.client.ClientResponse.create(
                                    org.springframework.http.HttpStatus.OK).build());
                }).contextWrite(org.springframework.security.core.context.ReactiveSecurityContextHolder
                        .withAuthentication(authentication));
        reactor.test.StepVerifier.create(operation).expectNextCount(1).verifyComplete();
        org.assertj.core.api.Assertions.assertThat(forwarded.get().headers().getFirst("Authorization"))
                .isEqualTo("Bearer verified-test-token");
        org.assertj.core.api.Assertions.assertThat(forwarded.get().headers())
                .doesNotContainKeys("X-User-Id", "X-User-Role", "X-Tenant-Id", "X-Internal-Secret");
    }

    @Test
    void anUnauthenticatedJwtIsNeverRelayedAsAnOutboundCredential() {
        var jwt = org.springframework.security.oauth2.jwt.Jwt.withTokenValue("unverified")
                .header("alg", "RS256").subject("unverified-user").build();
        var request = org.springframework.web.reactive.function.client.ClientRequest.create(
                org.springframework.http.HttpMethod.GET, java.net.URI.create("https://example.invalid/users")).build();
        var operation = pe.edu.vallegrande.vgmsnotifications.infrastructure.config.DependencyClientConfig.relayUserToken()
                .filter(request, outgoing -> {
                    assertThat(outgoing.headers().getFirst("Authorization")).isNull();
                    return reactor.core.publisher.Mono.just(org.springframework.web.reactive.function.client.ClientResponse
                            .create(org.springframework.http.HttpStatus.OK).build());
                }).contextWrite(org.springframework.security.core.context.ReactiveSecurityContextHolder.withAuthentication(
                        new org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationToken(jwt)));
        reactor.test.StepVerifier.create(operation).expectNextCount(1).verifyComplete();
    }

    @Test
    void userContractsAcceptBothIdFieldsAndPreserveTenantAndName() throws Exception {
        UUID id = UUID.randomUUID();
        UUID tenant = UUID.randomUUID();
        var response = json.readValue("{\"userId\":\"" + id + "\",\"firstName\":\"Ana\","
                + "\"lastName\":\"López\",\"tenantId\":\"" + tenant
                + "\",\"active\":true,\"extra\":42}", UserResponse.class);
        var profile = UserMapper.toDomain(response);
        assertThat(profile.id()).isEqualTo(id);
        assertThat(profile.tenantId()).isEqualTo(tenant.toString());
        assertThat(profile.active()).isTrue();
        assertThat(profile.displayName("Colegio")).isEqualTo("Ana López");
        assertThat(UserMapper.parseId(json.readValue("{\"id\":17}", UserResponse.class).id())).isNull();
    }

    @Test
    void attendanceDateAndJustificationPayloadPreserveRemoteContract() throws Exception {
        var response = json.readValue("{\"id\":77,\"estudianteId\":\"abc\","
                + "\"estado\":\"F\",\"fecha\":\"2026-10-15T08:00:00\"}", AttendanceResponse.class);
        var absence = AttendanceMapper.toDomain(response);
        assertThat(absence.date()).isEqualTo(LocalDate.of(2026, 10, 15));
        assertThat(json.writeValueAsString(AttendanceMapper.toRequest("nota", "foto", "motivo")))
                .contains("\"estado\":\"J\"", "\"justificacionNota\":\"nota\"",
                        "\"justificacionFotoUrl\":\"foto\"", "\"motivoCambio\":\"motivo\"");
    }

    @Test
    void enrollmentMapsExternalStudentIdentifierToUuid() throws Exception {
        UUID id = UUID.randomUUID();
        var response = json.readValue("{\"studentId\":\"" + id + "\",\"gradeId\":3,"
                + "\"sectionId\":2,\"yearId\":2026}", EnrollmentResponse.class);
        assertThat(EnrollmentMapper.toDomain(response).studentId()).isEqualTo(id);
        assertThat(EnrollmentMapper.toDomain(response).gradeId()).isEqualTo(3);
    }

}
