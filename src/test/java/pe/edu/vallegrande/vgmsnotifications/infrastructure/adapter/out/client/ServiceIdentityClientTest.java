package pe.edu.vallegrande.vgmsnotifications.infrastructure.adapter.out.client;

import static org.assertj.core.api.Assertions.assertThat;
import java.util.List;
import java.util.concurrent.atomic.AtomicInteger;
import okhttp3.mockwebserver.MockResponse;
import okhttp3.mockwebserver.MockWebServer;
import org.junit.jupiter.api.Test;
import org.springframework.mock.env.MockEnvironment;
import org.springframework.security.core.context.ReactiveSecurityContextHolder;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationToken;
import org.springframework.web.reactive.function.client.WebClient;
import pe.edu.vallegrande.vgmsnotifications.domain.exception.DependencyFailureException;
import pe.edu.vallegrande.vgmsnotifications.domain.exception.DependencyUnavailableException;
import pe.edu.vallegrande.vgmsnotifications.infrastructure.adapter.out.client.security.OidcServiceIdentityClientAdapter;
import pe.edu.vallegrande.vgmsnotifications.infrastructure.config.DependencyClientConfig;
import reactor.core.publisher.Mono;
import reactor.test.StepVerifier;

class ServiceIdentityClientTest {
    private static final String ACCESS = new com.nimbusds.jwt.PlainJWT(new com.nimbusds.jwt.JWTClaimsSet.Builder()
            .claim("tenant_id", java.util.UUID.randomUUID().toString()).build()).serialize();
    @Test void clientCredentialsAreScopedAndConcurrentRequestsShareOneToken() throws Exception {
        try (var server = new MockWebServer()) {
            server.enqueue(response("notifications.user.read"));
            var identity = identity(server);
            StepVerifier.create(Mono.zip(identity.token("user"), identity.token("user")))
                    .assertNext(pair -> assertThat(pair.getT1()).isEqualTo(pair.getT2())).verifyComplete();
            assertThat(server.getRequestCount()).isEqualTo(1);
            var request = server.takeRequest();
            assertThat(request.getBody().readUtf8()).contains("grant_type=client_credentials", "scope=notifications.user.read",
                    "client_id=fixture-client", "client_secret=fixture");
            assertThat(request.getHeader("X-Internal-Secret")).isNull();
        }
    }
    @Test void insufficientScopesAreRejectedAndFailuresAreNotCached() throws Exception {
        try (var server = new MockWebServer()) {
            server.enqueue(response("unrelated.read"));server.enqueue(response("notifications.user.read"));
            var identity = identity(server);
            StepVerifier.create(identity.token("user")).expectError(DependencyFailureException.class).verify();
            StepVerifier.create(identity.token("user")).expectNext(ACCESS).verifyComplete();
            assertThat(server.getRequestCount()).isEqualTo(2);
        }
    }
    @Test void absentCredentialsDoNotCallTheProvider() {
        var calls = new AtomicInteger();
        var identity = new OidcServiceIdentityClientAdapter(WebClient.builder().exchangeFunction(request -> {
            calls.incrementAndGet();return Mono.error(new AssertionError("Unexpected provider request"));
        }), new MockEnvironment());
        StepVerifier.create(identity.token("user")).expectError(DependencyUnavailableException.class).verify();
        StepVerifier.create(identity.token("unrecognized")).expectError(DependencyUnavailableException.class).verify();
        assertThat(calls.get()).isZero();
    }
    @Test void mobileReadsUseAServiceBearerAndDiscardAllForwardedIdentityHeaders() {
        var builder = WebClient.builder().exchangeFunction(request -> {
            assertThat(request.url().getPath()).isEqualTo("/api/v1/internal/notifications/users/record");
            assertThat(request.headers().getFirst("Authorization")).isEqualTo("Bearer fixture-service");
            assertThat(request.headers()).doesNotContainKeys("X-Internal-Secret", "X-User-Id", "X-User-Role", "X-Tenant-Id");
            return Mono.just(org.springframework.web.reactive.function.client.ClientResponse.create(org.springframework.http.HttpStatus.OK).build());
        });
        var client = builder.filter(DependencyClientConfig.relayUserToken())
                .filter(DependencyClientConfig.serviceCredential(destination -> Mono.just("fixture-service"), "user", false)).build();
        var jwt = Jwt.withTokenValue("mobile-access").header("alg", "HS256").subject("parent").claim("scope", "mobile").build();
        StepVerifier.create(client.get().uri("https://user.example.test/api/v1/users/record")
                .header("X-Internal-Secret", "fixture").header("X-User-Role", "ADMIN").header("X-User-Id", "forged")
                .header("X-Tenant-Id", "forged").exchangeToMono(response -> response.releaseBody()).contextWrite(
                        ReactiveSecurityContextHolder.withAuthentication(new JwtAuthenticationToken(jwt, List.of())))).verifyComplete();
    }
    @Test void webRequestsKeepTheirVerifiedBearerWithoutFetchingAServiceToken() {
        var client = WebClient.builder().exchangeFunction(request -> {
            assertThat(request.url().getPath()).isEqualTo("/api/v1/users/record");
            assertThat(request.headers().getFirst("Authorization")).isEqualTo("Bearer verified-web");
            return Mono.just(org.springframework.web.reactive.function.client.ClientResponse.create(org.springframework.http.HttpStatus.OK).build());
        }).filter(DependencyClientConfig.relayUserToken()).filter(DependencyClientConfig.serviceCredential(
                destination -> Mono.error(new AssertionError("Unexpected service token")), "user", false)).build();
        var jwt = Jwt.withTokenValue("verified-web").header("alg", "RS256").subject("user").build();
        StepVerifier.create(client.get().uri("https://user.example.test/api/v1/users/record").exchangeToMono(response -> response.releaseBody())
                .contextWrite(ReactiveSecurityContextHolder.withAuthentication(new JwtAuthenticationToken(jwt, List.of())))).verifyComplete();
    }
    @Test void serviceTokenCannotCrossTheRequestedTenant() throws Exception {
        try (var server = new MockWebServer()) {
            server.enqueue(response("notifications.user.read"));
            StepVerifier.create(identity(server).token("user").contextWrite(context -> context.put(
                    pe.edu.vallegrande.vgmsnotifications.infrastructure.security.RequestTenant.KEY,
                    java.util.UUID.randomUUID())))
                    .expectError(DependencyFailureException.class).verify();
        }
    }
    @Test void tenantConfigurationSelectsItsOwnClientCredentials() throws Exception {
        try (var server = new MockWebServer()) {
            server.enqueue(response("notifications.user.read"));
            var tenant = java.util.UUID.fromString(com.nimbusds.jwt.JWTParser.parse(ACCESS)
                    .getJWTClaimsSet().getStringClaim("tenant_id"));
            String prefix = "security.service-clients.user.tenants." + tenant + ".";
            var identity = new OidcServiceIdentityClientAdapter(WebClient.builder(), new MockEnvironment()
                    .withProperty("security.service-token-uri", server.url("/token").toString())
                    .withProperty(prefix + "client-id", "tenant-client")
                    .withProperty(prefix + "client-secret", "tenant-fixture"));
            StepVerifier.create(identity.token("user").contextWrite(context -> context.put(
                    pe.edu.vallegrande.vgmsnotifications.infrastructure.security.RequestTenant.KEY, tenant)))
                    .expectNext(ACCESS).verifyComplete();
            assertThat(server.takeRequest().getBody().readUtf8()).contains("client_id=tenant-client", "client_secret=tenant-fixture");
        }
    }
    private OidcServiceIdentityClientAdapter identity(MockWebServer server) {
        return new OidcServiceIdentityClientAdapter(WebClient.builder(), new MockEnvironment()
                .withProperty("security.service-token-uri", server.url("/token").toString())
                .withProperty("security.service-clients.user.client-id", "fixture-client")
                .withProperty("security.service-clients.user.client-secret", "fixture"));
    }
    private MockResponse response(String scope) {
        return new MockResponse().addHeader("Content-Type", "application/json").setBody(
                "{\"access_token\":\"" + ACCESS + "\",\"token_type\":\"Bearer\",\"expires_in\":60,\"scope\":\"" + scope + "\"}");
    }
}
