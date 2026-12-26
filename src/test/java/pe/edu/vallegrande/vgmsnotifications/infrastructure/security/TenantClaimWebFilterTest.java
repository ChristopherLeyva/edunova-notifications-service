package pe.edu.vallegrande.vgmsnotifications.infrastructure.security;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicReference;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.mock.http.server.reactive.MockServerHttpRequest;
import org.springframework.mock.web.server.MockServerWebExchange;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.context.ReactiveSecurityContextHolder;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationToken;
import org.springframework.web.server.WebFilterChain;
import reactor.test.StepVerifier;

class TenantClaimWebFilterTest {

    private final TenantClaimWebFilter filter = new TenantClaimWebFilter();
    private final AtomicReference<Optional<UUID>> observed = new AtomicReference<>();
    private final WebFilterChain chain = exchange -> RequestTenant.getCurrentTenantId()
            .doOnNext(observed::set).then();

    @Test
    void clientCannotChooseTenantWithAnUnverifiedHeader() {
        UUID forged = UUID.randomUUID();
        var exchange = MockServerWebExchange.from(MockServerHttpRequest.get("/api/v1/notifications")
                .header("X-Tenant-Id", forged.toString()));

        StepVerifier.create(filter.filter(exchange, chain)).verifyComplete();

        assertThat(observed.get()).isEmpty();
    }

    @Test
    void verifiedJwtClaimSuppliesTenant() {
        UUID tenant = UUID.randomUUID();
        Jwt jwt = Jwt.withTokenValue("verified")
                .header("alg", "none")
                .claim("sub", UUID.randomUUID().toString())
                .claim("tenantId", tenant.toString())
                .build();
        JwtAuthenticationToken authentication = new JwtAuthenticationToken(jwt,
                java.util.List.of(new SimpleGrantedAuthority("ROLE_PARENT")));
        assertThat(authentication.isAuthenticated()).isTrue();
        var exchange = MockServerWebExchange.from(MockServerHttpRequest.get("/api/v1/notifications"));

        StepVerifier.create(filter.filter(exchange, chain)
                .contextWrite(ReactiveSecurityContextHolder.withAuthentication(authentication)))
                .verifyComplete();

        assertThat(observed.get()).contains(tenant);
    }

    @org.junit.jupiter.params.ParameterizedTest
    @org.junit.jupiter.params.provider.NullAndEmptySource
    @org.junit.jupiter.params.provider.ValueSource(strings = {" ", "not-a-tenant", "00000000-0000-0000-0000-000000000000"})
    void invalidTenantClaimsNeverFallBackToAClientHeaderOrDefaultInstitution(String tenantClaim) {
        var builder = Jwt.withTokenValue("verified").header("alg", "none").subject(UUID.randomUUID().toString());
        if (tenantClaim != null) builder.claim("tenantId", tenantClaim);
        var authentication = new JwtAuthenticationToken(builder.build(),
                java.util.List.of(new SimpleGrantedAuthority("ROLE_TEACHER")));
        var exchange = MockServerWebExchange.from(MockServerHttpRequest.get("/api/v1/notifications/conversations")
                .header("X-Tenant-Id", UUID.randomUUID().toString()));

        StepVerifier.create(filter.filter(exchange, chain)
                        .contextWrite(ReactiveSecurityContextHolder.withAuthentication(authentication)))
                .expectErrorSatisfies(error -> {
                    assertThat(error).isInstanceOf(org.springframework.web.server.ResponseStatusException.class);
                    assertThat(((org.springframework.web.server.ResponseStatusException) error).getStatusCode().value())
                            .isEqualTo(403);
                }).verify();
        assertThat(observed.get()).isNull();
    }

    @Test
    void validatedGatewayContextIsPreserved() {
        UUID tenant = UUID.randomUUID();
        var exchange = MockServerWebExchange.from(MockServerHttpRequest.post("/api/v1/notifications/deliveries")
                .header("X-Internal-Request", "gateway")
                .header("X-Internal-Secret", "shared")
                .header("X-Tenant-Id", tenant.toString()));

        StepVerifier.create(new GatewayTrustWebFilter("shared").filter(exchange,
                trustedExchange -> filter.filter(trustedExchange, chain)))
                .verifyComplete();

        assertThat(observed.get()).contains(tenant);
    }

    @Test
    @DisplayName("el ADMIN sin sede en el token usa la que resolvio el gateway")
    void gatewayStampedTenantServesAnAdminWithoutTenantClaim() {
        UUID tenant = UUID.randomUUID();
        Jwt jwt = Jwt.withTokenValue("verified").header("alg", "none")
                .claim("sub", UUID.randomUUID().toString()).build();
        var auth = new JwtAuthenticationToken(jwt, java.util.List.of(new SimpleGrantedAuthority("ROLE_ADMIN")));
        var exchange = MockServerWebExchange.from(MockServerHttpRequest
                .get("/api/v1/notifications/inbox/users/" + UUID.randomUUID())
                .header("X-Internal-Request", "gateway")
                .header("X-Internal-Secret", "shared")
                .header("X-Tenant-Id", tenant.toString()));
        TenantClaimWebFilter trusted = new TenantClaimWebFilter(new GatewayTrustWebFilter("shared"));

        StepVerifier.create(new GatewayTrustWebFilter("shared").filter(exchange,
                        trustedExchange -> trusted.filter(trustedExchange, chain))
                .contextWrite(ReactiveSecurityContextHolder.withAuthentication(auth)))
                .verifyComplete();

        assertThat(observed.get()).contains(tenant);
    }

    @Test
    @DisplayName("sin el secreto interno el ADMIN sin sede se rechaza en la bandeja")
    void adminWithoutTenantClaimNeedsTheSharedSecret() {
        Jwt jwt = Jwt.withTokenValue("verified").header("alg", "none")
                .claim("sub", UUID.randomUUID().toString()).build();
        var auth = new JwtAuthenticationToken(jwt, java.util.List.of(new SimpleGrantedAuthority("ROLE_ADMIN")));
        var exchange = MockServerWebExchange.from(MockServerHttpRequest
                .get("/api/v1/notifications/inbox/users/" + UUID.randomUUID())
                .header("X-Tenant-Id", UUID.randomUUID().toString()));
        TenantClaimWebFilter untrusted = new TenantClaimWebFilter(new GatewayTrustWebFilter("shared"));

        StepVerifier.create(untrusted.filter(exchange, chain)
                        .contextWrite(ReactiveSecurityContextHolder.withAuthentication(auth)))
                .expectErrorSatisfies(error -> assertThat(error)
                        .isInstanceOf(org.springframework.web.server.ResponseStatusException.class)
                        .extracting(value -> ((org.springframework.web.server.ResponseStatusException) value).getStatusCode().value())
                        .isEqualTo(403))
                .verify();
    }

    @Test
    void administratorCanExplicitlySelectAConversationInstitution() {
        UUID original = UUID.randomUUID(), selected = UUID.randomUUID();
        Jwt jwt = Jwt.withTokenValue("verified").header("alg", "none")
                .claim("sub", UUID.randomUUID().toString()).claim("tenantId", original.toString()).build();
        var auth = new JwtAuthenticationToken(jwt, java.util.List.of(new SimpleGrantedAuthority("ROLE_ADMIN")));
        var exchange = MockServerWebExchange.from(MockServerHttpRequest.get(
                "/api/v1/notifications/conversations?institutionId=" + selected));
        StepVerifier.create(filter.filter(exchange, chain)
                .contextWrite(ReactiveSecurityContextHolder.withAuthentication(auth))).verifyComplete();
        assertThat(observed.get()).contains(selected);
    }

    @Test
    void parentCannotSelectAnotherConversationInstitution() {
        UUID original = UUID.randomUUID();
        Jwt jwt = Jwt.withTokenValue("verified").header("alg", "none")
                .claim("sub", UUID.randomUUID().toString()).claim("tenantId", original.toString()).build();
        var auth = new JwtAuthenticationToken(jwt, java.util.List.of(new SimpleGrantedAuthority("ROLE_PARENT")));
        var exchange = MockServerWebExchange.from(MockServerHttpRequest.get(
                "/api/v1/notifications/conversations?institutionId=" + UUID.randomUUID()));
        StepVerifier.create(filter.filter(exchange, chain)
                .contextWrite(ReactiveSecurityContextHolder.withAuthentication(auth)))
                .expectErrorSatisfies(error -> assertThat(error)
                        .isInstanceOf(org.springframework.web.server.ResponseStatusException.class)
                        .extracting(value -> ((org.springframework.web.server.ResponseStatusException) value).getStatusCode().value())
                        .isEqualTo(403)).verify();
        assertThat(observed.get()).isNull();
    }

    @Test
    void institutionParameterDoesNotOverrideOtherModules() {
        UUID original = UUID.randomUUID();
        Jwt jwt = Jwt.withTokenValue("verified").header("alg", "none")
                .claim("sub", UUID.randomUUID().toString()).claim("tenantId", original.toString()).build();
        var auth = new JwtAuthenticationToken(jwt, java.util.List.of(new SimpleGrantedAuthority("ROLE_ADMIN")));
        var exchange = MockServerWebExchange.from(MockServerHttpRequest.get(
                "/api/v1/notifications/history?institutionId=" + UUID.randomUUID()));
        StepVerifier.create(filter.filter(exchange, chain)
                .contextWrite(ReactiveSecurityContextHolder.withAuthentication(auth))).verifyComplete();
        assertThat(observed.get()).contains(original);
    }
    @Test
    void adminEventWritesRequireTenantBeforeReachingTheHandler() {
        Jwt jwt = Jwt.withTokenValue("verified-filter-unit-test").header("alg", "none")
                .subject(UUID.randomUUID().toString()).build();
        var authentication = new JwtAuthenticationToken(jwt,
                java.util.List.of(new SimpleGrantedAuthority("ROLE_ADMIN")));
        var exchange = MockServerWebExchange.from(MockServerHttpRequest.post("/api/v1/notifications/events")
                .header("X-Tenant-Id", UUID.randomUUID().toString()));
        var reached = new java.util.concurrent.atomic.AtomicBoolean();
        StepVerifier.create(filter.filter(exchange, request -> {
                    reached.set(true);
                    return reactor.core.publisher.Mono.empty();
                }).contextWrite(ReactiveSecurityContextHolder.withAuthentication(authentication)))
                .expectErrorSatisfies(error -> assertThat(error)
                        .isInstanceOf(org.springframework.web.server.ResponseStatusException.class)
                        .extracting(value -> ((org.springframework.web.server.ResponseStatusException)value).getStatusCode().value())
                        .isEqualTo(403)).verify();
        assertThat(reached.get()).isFalse();
    }

}
