package pe.edu.vallegrande.vgmsnotifications.infrastructure.security;

import com.nimbusds.jose.JOSEObjectType;
import com.nimbusds.jose.JWSAlgorithm;
import com.nimbusds.jose.JWSHeader;
import com.nimbusds.jose.crypto.RSASSASigner;
import com.nimbusds.jose.jwk.JWKSet;
import com.nimbusds.jose.jwk.RSAKey;
import com.nimbusds.jose.jwk.gen.RSAKeyGenerator;
import com.nimbusds.jwt.JWTClaimsSet;
import com.nimbusds.jwt.SignedJWT;
import java.time.Instant;
import java.util.Date;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import okhttp3.mockwebserver.MockResponse;
import okhttp3.mockwebserver.MockWebServer;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.reactive.WebFluxTest;
import org.springframework.context.annotation.Import;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.web.reactive.server.WebTestClient;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;

@WebFluxTest(SignedJwtSecurityTest.Probe.class)
@org.springframework.boot.test.autoconfigure.web.reactive.AutoConfigureWebTestClient(timeout = "30s")
@Import({ApiVersionWebFilter.class, SecurityConfig.class, SignedJwtSecurityTest.Probe.class,
        pe.edu.vallegrande.vgmsnotifications.infrastructure.config.DomainServicesConfig.class,
        pe.edu.vallegrande.vgmsnotifications.infrastructure.adapter.out.client.security.JwtEventPublisherClientAdapter.class})
class SignedJwtSecurityTest {
    private static final String ISSUER = "https://identity.school.example/realms/edunova";
    private static final String MOBILE_SECRET = UUID.randomUUID().toString();
    private static final String INTERNAL_CREDENTIAL = UUID.randomUUID().toString();
    private static final UUID MOBILE_PARENT = UUID.randomUUID();
    private static final RSAKey KEY;
    private static final MockWebServer KEYS = new MockWebServer();
    static {
        try {
            KEY = new RSAKeyGenerator(2048).keyID("security-test").generate();
            KEYS.start();
            KEYS.setDispatcher(new okhttp3.mockwebserver.Dispatcher() {
                @Override public MockResponse dispatch(okhttp3.mockwebserver.RecordedRequest request) {
                    return new MockResponse().addHeader("Content-Type", "application/json")
                            .setBody(new JWKSet(KEY.toPublicJWK()).toString());
                }
            });
        } catch (Exception error) {
            throw new ExceptionInInitializerError(error);
        }
    }

    @DynamicPropertySource
    static void properties(DynamicPropertyRegistry properties) {
        properties.add("spring.security.oauth2.resourceserver.jwt.issuer-uri", () -> ISSUER);
        properties.add("spring.security.oauth2.resourceserver.jwt.jwk-set-uri", () -> KEYS.url("/keys").toString());
        properties.add("spring.security.oauth2.resourceserver.jwt.audience", () -> "edunova-services");
        properties.add("jwt.mobile-secret", () -> MOBILE_SECRET);
        properties.add("internal-secret", () -> INTERNAL_CREDENTIAL);
        properties.add("security.event-publishers.attendance", () -> "vg-ms-attendance");
    }

    @Autowired WebTestClient client;
    @Autowired org.springframework.security.oauth2.jwt.ReactiveJwtDecoder decoder;

    @RestController
    static class Probe {
        @GetMapping("/api/v1/notifications/conversations")
        String allowed() { return "allowed"; }

        @org.springframework.web.bind.annotation.PostMapping("/api/v1/notifications/conversations")
        String createConversation() { return "created"; }

        @org.springframework.web.bind.annotation.PostMapping("/api/v1/notifications/conversations/{id}/messages")
        String sendMessage() { return "sent"; }

        @GetMapping("/api/v1/notifications/broadcasts/recipients")
        String recipients() { return "recipients"; }

        @org.springframework.web.bind.annotation.PostMapping("/api/v1/notifications/broadcasts")
        String broadcast() { return "sent"; }

        @org.springframework.web.bind.annotation.PostMapping("/api/v1/notifications/events")
        String publish() { return "accepted"; }
    }

    @Test
    void authenticatedAdministratorCannotUseAnUndeclaredRouteOrMethod() {
        String access = tokenForRole(ISSUER, "edunova-services", Instant.now().plusSeconds(300), "ADMIN");
        for (String prefix : List.of("/api/notifications", "/api/v1/notifications")) {
            client.get().uri(prefix + "/undeclared-operation")
                    .headers(headers -> headers.setBearerAuth(access)).exchange().expectStatus().isForbidden();
            client.patch().uri(prefix + "/conversations")
                    .headers(headers -> headers.setBearerAuth(access)).exchange().expectStatus().isForbidden();
        }
    }

    @Test
    void versionedRoutesRetainAuthenticationAndRoleRestrictions() {
        client.get().uri("/api/v1/notifications/conversations").exchange().expectStatus().isUnauthorized()
                .expectBody().jsonPath("$.success").isEqualTo(false).jsonPath("$.error.status").isEqualTo(401);
        client.get().uri("/api/v1/notifications/broadcasts/recipients")
                .headers(headers -> headers.setBearerAuth(tokenForRole(ISSUER, "edunova-services",
                        Instant.now().plusSeconds(300), "TEACHER", UUID.randomUUID(), null)))
                .exchange().expectStatus().isForbidden();
    }

    @Test
    void versionedRoutesCannotOverrideTheAuthenticatedInstitution() {
        client.get().uri("/api/v1/notifications/conversations?institutionId=" + UUID.randomUUID())
                .headers(headers -> headers.setBearerAuth(tokenForRole(ISSUER, "edunova-services",
                        Instant.now().plusSeconds(300), "TEACHER", UUID.randomUUID(), null)))
                .exchange().expectStatus().isForbidden()
                .expectBody().jsonPath("$.success").isEqualTo(false).jsonPath("$.error.status").isEqualTo(403);
    }

    @AfterAll
    static void stop() throws Exception { KEYS.shutdown(); }

    @Test
    void administratorBearerCannotAccessInternalSessionIntrospection() {
        client.post().uri("/api/v1/internal/mobile/session-introspections")
                .headers(headers -> headers.setBearerAuth(tokenForRole(ISSUER, "edunova-services",
                        Instant.now().plusSeconds(300), "ADMIN", UUID.randomUUID(), null)))
                .header("X-Internal-Request", "gateway").header("X-Internal-Secret", "untrusted")
                .contentType(org.springframework.http.MediaType.APPLICATION_JSON)
                .bodyValue(Map.of("token", "header.payload.signature"))
                .exchange().expectStatus().isUnauthorized();
    }

    @Test
    void serviceAccountsCannotInheritAdministratorRoles() {
        UUID tenant = UUID.randomUUID();
        for (String service : List.of("vg-ms-attendance", "unconfigured-client")) {
            String credential = tokenForRole(ISSUER, "edunova-services", Instant.now().plusSeconds(300), "ADMIN", tenant, service);
            for (String route : List.of("/actuator/health", "/api/v1/notifications/history", "/api/v1/notifications/access-requests")) {
                client.get().uri(route).headers(headers -> headers.setBearerAuth(credential))
                        .exchange().expectStatus().isForbidden();
            }
            client.delete().uri("/api/v1/notifications/conversations/" + UUID.randomUUID())
                    .headers(headers -> headers.setBearerAuth(credential)).exchange().expectStatus().isForbidden();
        }
        // A configured publisher retains its single event-publication permission even if realm roles are excessive.
        client.post().uri("/api/v1/notifications/events")
                .headers(headers -> headers.setBearerAuth(tokenForRole(ISSUER, "edunova-services",
                        Instant.now().plusSeconds(300), "ADMIN", tenant, "vg-ms-attendance")))
                .exchange().expectStatus().isOk();
    }

    @Test
    void protectedConversationReadWithoutBearerTokenReturns401() {
        client.get().uri("/api/v1/notifications/conversations")
                .exchange().expectStatus().isUnauthorized();
    }

    @Test
    void validSignedTokenIsAccepted() throws Exception {
        request(token(ISSUER, "edunova-services", Instant.now().plusSeconds(300)))
                .exchange().expectStatus().isOk();
    }

    @Test
    void wrongIssuerIsRejectedWith401() throws Exception {
        String invalid = token("https://other.example/realms/dev", "edunova-services", Instant.now().plusSeconds(300));
        reactor.test.StepVerifier.create(decoder.decode(invalid))
                .expectError(org.springframework.security.oauth2.jwt.JwtValidationException.class).verify();
        request(invalid)
                .header("X-Correlation-ID", "security-test-reference")
                .exchange().expectStatus().isUnauthorized()
                .expectHeader().valueEquals("X-Correlation-ID", "security-test-reference");
    }

    @Test
    void expiredSignedTokenIsRejectedWith401() throws Exception {
        String invalid = token(ISSUER, "edunova-services", Instant.now().minusSeconds(180));
        reactor.test.StepVerifier.create(decoder.decode(invalid))
                .expectError(org.springframework.security.oauth2.jwt.JwtValidationException.class).verify();
        request(invalid)
                .exchange().expectStatus().isUnauthorized();
    }

    @Test
    void wrongAudienceIsRejectedWith401() throws Exception {
        request(token(ISSUER, "other-service", Instant.now().plusSeconds(300)))
                .exchange().expectStatus().isUnauthorized();
    }

    @Test
    void forgedInternalHeadersWithoutTheCredentialDoNotAuthenticate() {
        client.get().uri("/api/v1/notifications/conversations")
                .header("X-Internal-Request", "gateway").header("X-User-Role", "ADMIN")
                .header("X-User-Id", UUID.randomUUID().toString())
                .exchange().expectStatus().isUnauthorized();
    }

    @Test
    void sharedCredentialCannotGrantAnAdministratorRole() {
        client.get().uri("/api/v1/notifications/conversations")
                .header("X-Internal-Request", "gateway").header("X-Internal-Secret", INTERNAL_CREDENTIAL)
                .header("X-User-Role", "ADMIN").header("X-User-Id", UUID.randomUUID().toString())
                .header("X-Tenant-Id", UUID.randomUUID().toString())
                .exchange().expectStatus().isUnauthorized();
    }

    @Test
    void untrustedTenantHeaderCannotFillAMissingClaim() {
        request(tokenForRole(ISSUER, "edunova-services", Instant.now().plusSeconds(300),
                "PARENT", null, null)).header("X-Tenant-Id", UUID.randomUUID().toString())
                .exchange().expectStatus().isForbidden();
    }

    @Test
    void eventPublicationRequiresAConfiguredServiceAccount() {
        Instant expiry = Instant.now().plusSeconds(300);
        UUID tenant = UUID.randomUUID();
        client.post().uri("/api/v1/notifications/events")
                .headers(h -> h.setBearerAuth(tokenForRole(ISSUER, "edunova-services", expiry, "ADMIN", tenant, null)))
                .exchange().expectStatus().isForbidden();
        client.post().uri("/api/v1/notifications/events")
                .headers(h -> h.setBearerAuth(tokenForRole(ISSUER, "edunova-services", expiry, "SERVICE", tenant, "vg-ms-attendance")))
                .exchange().expectStatus().isOk();
    }

    @Test
    void administratorWithoutTenantCannotPublishEventsOrSupplyATenantHeader() {
        String credential = tokenForRole(ISSUER, "edunova-services", Instant.now().plusSeconds(300),
                "ADMIN", null, null);
        client.post().uri("/api/v1/notifications/events")
                .headers(headers -> headers.setBearerAuth(credential))
                .header("X-Tenant-Id", UUID.randomUUID().toString())
                .contentType(org.springframework.http.MediaType.APPLICATION_JSON)
                .bodyValue(Map.of("eventType", "ABSENCE", "sourceService", "attendance", "payload", Map.of()))
                .exchange().expectStatus().isForbidden();
    }

    @Test
    void authenticatedUnknownRouteIsDenied() throws Exception {
        client.get().uri("/api/v1/notifications/unregistered")
                .headers(headers -> headers.setBearerAuth(token(ISSUER, "edunova-services", Instant.now().plusSeconds(300))))
                .exchange().expectStatus().isForbidden();
    }

    @Test
    void headersCannotElevateTheRoleOfAValidParentToken() throws Exception {
        client.post().uri("/api/v1/notifications/deliveries")
                .headers(headers -> headers.setBearerAuth(token(ISSUER, "edunova-services", Instant.now().plusSeconds(300))))
                .header("X-Internal-Request", "gateway")
                .header("X-Internal-Secret", INTERNAL_CREDENTIAL)
                .header("X-User-Role", "ADMIN")
                .exchange().expectStatus().isForbidden();
    }

    @Test
    void existingEducomTokenWorksThroughTheCredentialedGateway() throws Exception {
        mobileRequest(mobileToken(MOBILE_SECRET, Instant.now().plusSeconds(300)), MOBILE_PARENT)
                .exchange().expectStatus().isOk();
    }

    @Test
    void mobileTokenWithAnInvalidSignatureIsRejected() throws Exception {
        mobileRequest(mobileToken(UUID.randomUUID().toString(), Instant.now().plusSeconds(300)),
                MOBILE_PARENT).exchange().expectStatus().isUnauthorized();
    }

    @Test
    void mobileTokenCannotBeUsedWithoutTheGatewayCredential() throws Exception {
        request(mobileToken(MOBILE_SECRET, Instant.now().plusSeconds(300)))
                .exchange().expectStatus().isUnauthorized();
    }

    @Test
    void mobileTokenCannotUseAnotherForwardedUser() throws Exception {
        mobileRequest(mobileToken(MOBILE_SECRET, Instant.now().plusSeconds(300)), UUID.randomUUID())
                .exchange().expectStatus().isUnauthorized();
    }

    @Test
    void expiredMobileTokenIsRejected() throws Exception {
        mobileRequest(mobileToken(MOBILE_SECRET, Instant.now().minusSeconds(180)), MOBILE_PARENT)
                .exchange().expectStatus().isUnauthorized();
    }

    @Test
    void mobileTokenCannotAcquireAnAdministratorRoleFromHeaders() throws Exception {
        client.post().uri("/api/v1/notifications/deliveries")
                .headers(headers -> headers.setBearerAuth(mobileToken(MOBILE_SECRET, Instant.now().plusSeconds(300))))
                .header("X-Internal-Request", "gateway")
                .header("X-Internal-Secret", INTERNAL_CREDENTIAL)
                .header("X-User-Id", MOBILE_PARENT.toString()).header("X-User-Role", "ADMIN")
                .exchange().expectStatus().isForbidden();
    }

    private WebTestClient.RequestHeadersSpec<?> mobileRequest(String token, UUID forwardedUser) {
        return client.get().uri("/api/v1/notifications/conversations")
                .headers(headers -> headers.setBearerAuth(token))
                .header("X-Internal-Request", "gateway")
                .header("X-Internal-Secret", INTERNAL_CREDENTIAL)
                .header("X-User-Id", forwardedUser.toString()).header("X-User-Role", "PARENT")
                .header("X-Tenant-Id", UUID.randomUUID().toString());
    }

    private String mobileToken(String secret, Instant expiry) {
        try {
            var claims = new JWTClaimsSet.Builder().subject(MOBILE_PARENT.toString())
                    .issueTime(Date.from(Instant.now().minusSeconds(600))).expirationTime(Date.from(expiry))
                    .claim("scope", "mobile").claim("session_id", UUID.randomUUID().toString())
                    .claim("device_id", UUID.randomUUID().toString()).build();
            var jwt = new SignedJWT(new JWSHeader(JWSAlgorithm.HS256), claims);
            jwt.sign(new com.nimbusds.jose.crypto.MACSigner(secret));
            return jwt.serialize();
        } catch (Exception error) {
            throw new IllegalStateException(error);
        }
    }

    @Test
    void parentCanReplyButCannotStartAnInstitutionalConversation() {
        String parent = token(ISSUER, "edunova-services", Instant.now().plusSeconds(300));
        client.post().uri("/api/v1/notifications/conversations")
                .headers(headers -> headers.setBearerAuth(parent)).exchange().expectStatus().isForbidden();
        client.post().uri("/api/v1/notifications/conversations/{id}/messages", UUID.randomUUID())
                .headers(headers -> headers.setBearerAuth(parent)).exchange().expectStatus().isOk();
    }

    @Test
    void parentCannotPinTheSharedConversation() {
        client.put().uri("/api/v1/notifications/conversations/" + UUID.randomUUID() + "/pin")
                .headers(headers -> headers.setBearerAuth(token(ISSUER, "edunova-services", Instant.now().plusSeconds(300))))
                .exchange().expectStatus().isForbidden();
    }

    @org.junit.jupiter.params.ParameterizedTest
    @org.junit.jupiter.params.provider.ValueSource(strings = {
            "ADMIN", "DIRECTOR", "COORDINATOR", "SECRETARY", "DEVELOPER"
    })
    void signedManagementTokenCanReadBroadcastRecipients(String role) {
        client.get().uri("/api/v1/notifications/broadcasts/recipients")
                .headers(headers -> headers.setBearerAuth(tokenForRole(ISSUER, "edunova-services",
                        Instant.now().plusSeconds(300), role)))
                .exchange().expectStatus().isOk();
    }

    @Test
    void teacherCanBroadcastButCannotEnumerateRecipients() {
        String credential = tokenForRole(ISSUER, "edunova-services",
                Instant.now().plusSeconds(300), "TEACHER");
        client.get().uri("/api/v1/notifications/broadcasts/recipients")
                .headers(headers -> headers.setBearerAuth(credential))
                .exchange().expectStatus().isForbidden();
        client.post().uri("/api/v1/notifications/broadcasts")
                .headers(headers -> headers.setBearerAuth(credential))
                .exchange().expectStatus().isOk();
    }

    @Test
    void teacherCannotListOrDecideMobileAccessRequests() {
        String credential = tokenForRole(ISSUER, "edunova-services",
                Instant.now().plusSeconds(300), "TEACHER");
        client.get().uri("/api/v1/notifications/access-requests")
                .headers(headers -> headers.setBearerAuth(credential))
                .exchange().expectStatus().isForbidden();
        for (String decision : List.of("approve", "reject")) {
            client.post().uri("/api/v1/notifications/access-requests/" + UUID.randomUUID() + "/" + decision)
                    .headers(headers -> headers.setBearerAuth(credential))
                    .exchange().expectStatus().isForbidden();
        }
    }

    @Test
    void teacherCannotManageParentDevices() {
        client.get().uri("/api/v1/mobile/devices")
                .headers(headers -> headers.setBearerAuth(tokenForRole(ISSUER, "edunova-services",
                        Instant.now().plusSeconds(300), "TEACHER")))
                .exchange().expectStatus().isForbidden();
    }

    @Test
    void unknownRoleCannotReadAnInboxEvenWhenAuthenticated() {
        client.get().uri("/api/v1/notifications/inbox/users/" + UUID.randomUUID())
                .headers(headers -> headers.setBearerAuth(tokenForRole(ISSUER, "edunova-services",
                        Instant.now().plusSeconds(300), "UNRECOGNIZED")))
                .exchange().expectStatus().isForbidden();
    }

    @Test
    void serviceDoesNotGrantCrossOriginAccessOrAuthenticatePreflight() {
        client.options().uri("/api/v1/notifications/conversations")
                .header("Origin", "https://untrusted.example")
                .header("Access-Control-Request-Method", "POST")
                .header("Access-Control-Request-Headers", "Authorization")
                .exchange().expectStatus().isUnauthorized()
                .expectHeader().doesNotExist("Access-Control-Allow-Origin")
                .expectHeader().doesNotExist("Access-Control-Allow-Credentials");
    }

    /** Discover production controller mappings so a new protected route joins this matrix automatically. */
    static java.util.stream.Stream<org.junit.jupiter.params.provider.Arguments> protectedRoutes() throws Exception {
        var scanner = new org.springframework.context.annotation.ClassPathScanningCandidateComponentProvider(false);
        scanner.addIncludeFilter(new org.springframework.core.type.filter.AnnotationTypeFilter(RestController.class));
        var endpoints = new java.util.TreeSet<String>();
        for (var bean : scanner.findCandidateComponents(
                "pe.edu.vallegrande.vgmsnotifications.infrastructure.adapter.in.rest.controller")) {
            Class<?> controller = Class.forName(bean.getBeanClassName());
            var base = org.springframework.core.annotation.AnnotatedElementUtils.findMergedAnnotation(
                    controller, org.springframework.web.bind.annotation.RequestMapping.class);
            String[] prefixes = base == null || base.path().length == 0 ? new String[]{""} : base.path();
            for (var handler : controller.getDeclaredMethods()) {
                var mapping = org.springframework.core.annotation.AnnotatedElementUtils.findMergedAnnotation(
                        handler, org.springframework.web.bind.annotation.RequestMapping.class);
                if (mapping == null) continue;
                String[] suffixes = mapping.path().length == 0 ? new String[]{""} : mapping.path();
                for (String prefix : prefixes) for (String suffix : suffixes) {
                    String path = prefix + suffix;
                    String authorizationPath = path;
                    boolean publicRoute = authorizationPath.equals("/api/v1/mobile/auth/access-requests")
                            || authorizationPath.equals("/api/v1/mobile/auth/refresh")
                            || authorizationPath.equals("/api/v1/mobile/auth/access-requests/{requestId}/status")
                            || authorizationPath.equals("/api/v1/mobile/auth/access-requests/{requestId}/enter");
                    if (publicRoute) continue;
                    org.assertj.core.api.Assertions.assertThat(mapping.method()).as("Explicit HTTP method for %s", path).isNotEmpty();
                    for (var method : mapping.method()) endpoints.add(method.name() + " " + path);
                }
            }
        }
        org.assertj.core.api.Assertions.assertThat(endpoints.size()).isGreaterThan(40);
        return endpoints.stream().flatMap(endpoint -> java.util.stream.Stream.of("missing", "expired", "wrong-issuer")
                .map(credential -> org.junit.jupiter.params.provider.Arguments.of(endpoint, credential)));
    }

    @org.junit.jupiter.params.ParameterizedTest(name = "{0}: {1} credential returns 401")
    @org.junit.jupiter.params.provider.MethodSource("protectedRoutes")
    void everyProtectedControllerMappingRejectsMissingExpiredAndWrongIssuerTokens(String endpoint, String credential) {
        String[] parts = endpoint.split(" ", 2);
        String path = parts[1].replaceAll("\\{[^}]+}", UUID.randomUUID().toString());
        var request = client.method(org.springframework.http.HttpMethod.valueOf(parts[0])).uri(path);
        if (!credential.equals("missing")) {
            String issuer = credential.equals("wrong-issuer") ? "https://other.example/realms/dev" : ISSUER;
            Instant expiry = credential.equals("expired") ? Instant.now().minusSeconds(180) : Instant.now().plusSeconds(300);
            request.headers(headers -> headers.setBearerAuth(token(issuer, "edunova-services", expiry)));
        }
        request.exchange().expectStatus().isUnauthorized();
    }

    private WebTestClient.RequestHeadersSpec<?> request(String token) {
        return client.get().uri("/api/v1/notifications/conversations").headers(headers -> headers.setBearerAuth(token));
    }

    private String token(String issuer, String audience, Instant expiry) {
        return tokenForRole(issuer, audience, expiry, "PARENT");
    }

    private String tokenForRole(String issuer, String audience, Instant expiry, String role) {
        return tokenForRole(issuer, audience, expiry, role, UUID.randomUUID(), null);
    }

    private String tokenForRole(String issuer, String audience, Instant expiry, String role, UUID tenant, String service) {
        try {
        var claims = new JWTClaimsSet.Builder().issuer(issuer).audience(audience)
                .subject(UUID.randomUUID().toString()).issueTime(Date.from(Instant.now().minusSeconds(600)))
                .expirationTime(Date.from(expiry))
                .claim("realm_access", Map.of("roles", List.of(role)));
        if (tenant != null) claims.claim("tenantId", tenant.toString());
        if (service != null) claims.claim("azp", service).claim("preferred_username", "service-account-" + service);
        var jwt = new SignedJWT(new JWSHeader.Builder(JWSAlgorithm.RS256).keyID(KEY.getKeyID())
                .type(JOSEObjectType.JWT).build(), claims.build());
        jwt.sign(new RSASSASigner(KEY));
        return jwt.serialize();
        } catch (Exception error) {
            throw new IllegalStateException(error);
        }
    }
}
