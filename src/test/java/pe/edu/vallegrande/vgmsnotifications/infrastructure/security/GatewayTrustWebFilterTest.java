package pe.edu.vallegrande.vgmsnotifications.infrastructure.security;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicReference;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.mock.http.server.reactive.MockServerHttpRequest;
import org.springframework.mock.web.server.MockServerWebExchange;
import org.springframework.web.server.WebFilterChain;
import reactor.test.StepVerifier;

/**
 * El id institucional (X-User-Id) estampado por el gateway es el que usan el front y
 * la base de datos; el sub de Keycloak no siempre coincide con él. Solo el secreto
 * interno lo convierte en identidad, nunca una cabecera de cliente.
 */
class GatewayTrustWebFilterTest {

    private static final String SHARED = "internal-shared-secret";

    private final AtomicReference<Optional<UUID>> observed = new AtomicReference<>();
    private final WebFilterChain chain = exchange -> RequestUser.getCurrentUserId()
            .doOnNext(observed::set).then();

    @Test
    void introspectionRequiresInternalCredentialEvenForBearerRequests() {
        for (boolean includeSecret : new boolean[] {false, true}) {
            var request = MockServerHttpRequest.post("/api/v1/internal/mobile/session-introspections")
                    .header("Authorization", "Bearer untrusted")
                    .header("X-Internal-Request", "gateway");
            if (includeSecret) request.header("X-Internal-Secret", SHARED);
            var exchange = MockServerWebExchange.from(request);
            StepVerifier.create(new GatewayTrustWebFilter(SHARED).filter(exchange,
                    ignored -> reactor.core.publisher.Mono.error(new AssertionError("Must not reach controller"))))
                    .verifyComplete();
            assertThat(exchange.getResponse().getStatusCode()).isEqualTo(org.springframework.http.HttpStatus.UNAUTHORIZED);
        }
    }

    @Test
    void introspectionAuthenticatesOnlyTheInternalService() {
        var exchange = MockServerWebExchange.from(MockServerHttpRequest.post("/api/v1/internal/mobile/session-introspections")
                .header("X-Internal-Request", "gateway").header("X-Internal-Secret", SHARED));
        var identity = new java.util.concurrent.atomic.AtomicReference<org.springframework.security.core.Authentication>();
        StepVerifier.create(new GatewayTrustWebFilter(SHARED).filter(exchange, ignored ->
                org.springframework.security.core.context.ReactiveSecurityContextHolder.getContext()
                        .doOnNext(context -> identity.set(context.getAuthentication())).then())).verifyComplete();
        assertThat(identity.get().getAuthorities()).extracting(org.springframework.security.core.GrantedAuthority::getAuthority)
                .containsExactly("ROLE_GATEWAY");
    }

    @Test
    @DisplayName("con el secreto interno el id del gateway llega al controlador")
    void trustedGatewayIdentityReachesTheHandler() {
        UUID institutionalId = UUID.randomUUID();
        var exchange = MockServerWebExchange.from(MockServerHttpRequest
                .get("/api/v1/notifications/inbox/users/" + institutionalId)
                .header("X-Internal-Request", "gateway")
                .header("X-Internal-Secret", SHARED)
                .header("X-User-Id", institutionalId.toString()));

        StepVerifier.create(new GatewayTrustWebFilter(SHARED).filter(exchange, chain)).verifyComplete();

        assertThat(observed.get()).contains(institutionalId);
    }

    @Test
    @DisplayName("sin el secreto compartido la cabecera no se convierte en identidad")
    void headerWithoutSharedSecretIsNotIdentity() {
        var exchange = MockServerWebExchange.from(MockServerHttpRequest
                .get("/api/v1/notifications/inbox/users/" + UUID.randomUUID())
                .header("X-Internal-Request", "gateway")
                .header("X-User-Id", UUID.randomUUID().toString()));

        StepVerifier.create(new GatewayTrustWebFilter(SHARED).filter(exchange, chain)).verifyComplete();

        assertThat(observed.get()).isEmpty();
    }

    @Test
    @DisplayName("una cabecera enviada directamente por un cliente se ignora")
    void clientCannotForgeItsOwnIdentity() {
        var exchange = MockServerWebExchange.from(MockServerHttpRequest
                .get("/api/v1/notifications/inbox/users/" + UUID.randomUUID())
                .header("X-User-Id", UUID.randomUUID().toString())
                .header("X-Tenant-Id", UUID.randomUUID().toString()));

        StepVerifier.create(new GatewayTrustWebFilter(SHARED).filter(exchange, chain)).verifyComplete();

        assertThat(observed.get()).isEmpty();
    }

    @Test
    @DisplayName("el id cero o mal formado no se usa como identidad")
    void zeroOrMalformedIdIsIgnored() {
        var zero = MockServerWebExchange.from(MockServerHttpRequest
                .get("/api/v1/notifications/inbox/users/x")
                .header("X-Internal-Request", "gateway")
                .header("X-Internal-Secret", SHARED)
                .header("X-User-Id", "00000000-0000-0000-0000-000000000000"));
        var malformed = MockServerWebExchange.from(MockServerHttpRequest
                .get("/api/v1/notifications/inbox/users/x")
                .header("X-Internal-Request", "gateway")
                .header("X-Internal-Secret", SHARED)
                .header("X-User-Id", "not-a-uuid"));

        StepVerifier.create(new GatewayTrustWebFilter(SHARED).filter(zero, chain)).verifyComplete();
        StepVerifier.create(new GatewayTrustWebFilter(SHARED).filter(malformed, chain)).verifyComplete();

        assertThat(observed.get()).isEmpty();
    }

    @Test
    @DisplayName("con secreto sin configurar no se confia en nada")
    void missingConfigurationDisablesTrust() {
        UUID declared = UUID.randomUUID();
        var exchange = MockServerWebExchange.from(MockServerHttpRequest
                .get("/api/v1/notifications/inbox/users/" + declared)
                .header("X-Internal-Request", "gateway")
                .header("X-Internal-Secret", "")
                .header("X-User-Id", declared.toString()));

        StepVerifier.create(new GatewayTrustWebFilter("").filter(exchange, chain)).verifyComplete();

        assertThat(observed.get()).isEmpty();
    }

    @Test
    @DisplayName("la sede estampada por el gateway solo se acepta con el secreto")
    void trustedTenantRequiresTheSharedSecret() {
        UUID tenant = UUID.randomUUID();
        var trusted = MockServerWebExchange.from(MockServerHttpRequest.get("/api/v1/notifications")
                .header("X-Internal-Request", "gateway")
                .header("X-Internal-Secret", SHARED)
                .header("X-Tenant-Id", tenant.toString()));
        var forged = MockServerWebExchange.from(MockServerHttpRequest.get("/api/v1/notifications")
                .header("X-Tenant-Id", tenant.toString()));

        assertThat(new GatewayTrustWebFilter(SHARED).trustedTenantId(trusted)).isEqualTo(tenant);
        assertThat(new GatewayTrustWebFilter(SHARED).trustedTenantId(forged)).isNull();
    }
}
