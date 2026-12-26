package pe.edu.vallegrande.vgmsnotifications.infrastructure.adapter.out.client.user;

import okhttp3.mockwebserver.MockResponse;
import okhttp3.mockwebserver.MockWebServer;
import static org.assertj.core.api.Assertions.assertThat;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.web.reactive.function.client.WebClient;
import reactor.test.StepVerifier;

import java.io.IOException;
import java.util.UUID;

class UserClientTest {

    private MockWebServer server;
    private UserClientAdapter client;

    @BeforeEach
    void setUp() {
        server = new MockWebServer();
        client = new UserClientAdapter(WebClient.builder(), "http://localhost:" + server.getPort(), pe.edu.vallegrande.vgmsnotifications.infrastructure.adapter.out.client.ServiceIdentityFixture.configured());
    }

    @AfterEach
    void tearDown() throws IOException {
        server.shutdown();
    }

    @Test
    void shouldReturnGuardians() {
        UUID parentId = UUID.randomUUID();
        server.enqueue(new MockResponse()
                .setBody("{\"success\":true,\"data\":[{\"parentId\":\"%s\"}]}".formatted(parentId))
                .addHeader("Content-Type", "application/json"));

        StepVerifier.create(client.getStudentGuardians(UUID.randomUUID()))
                .expectNextMatches(list -> list.size() == 1 && list.getFirst().equals(parentId))
                .verifyComplete();
    }

    @Test
    void shouldReturnAllParents() {
        UUID parentId = UUID.randomUUID();
        server.enqueue(new MockResponse()
                .setBody("{\"success\":true,\"data\":[{\"userId\":\"%s\"}]}".formatted(parentId))
                .addHeader("Content-Type", "application/json"));

        StepVerifier.create(client.getAllParents())
                .expectNextMatches(list -> list.size() == 1 && list.getFirst().equals(parentId))
                .verifyComplete();
    }

    @org.junit.jupiter.params.ParameterizedTest
    @org.junit.jupiter.params.provider.ValueSource(booleans = {false, true})
    void verifiesParentUsingServiceCredentialsDuringRequestAndApproval(boolean authenticatedApproval) throws Exception {
        UUID parent = UUID.randomUUID();
        server.enqueue(new MockResponse().addHeader("Content-Type", "application/json")
                .setBody("{\"success\":true,\"data\":{\"id\":\"%s\",\"firstName\":\"Ana\",\"lastName\":\"Pérez\",\"active\":true,\"roleCode\":\"PARENT\",\"tenantId\":\"%s\"}}"
                        .formatted(parent, UUID.randomUUID())));

        var operation = client.verifyParent("12345678", "999888777");
        if (authenticatedApproval) {
            var jwt = org.springframework.security.oauth2.jwt.Jwt.withTokenValue(UUID.randomUUID().toString())
                    .header("alg", "RS256").subject(UUID.randomUUID().toString()).build();
            var identity = new org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationToken(
                    jwt, java.util.List.of(new org.springframework.security.core.authority.SimpleGrantedAuthority("ROLE_ADMIN")));
            operation = operation.contextWrite(org.springframework.security.core.context.ReactiveSecurityContextHolder
                    .withAuthentication(identity));
        }
        StepVerifier.create(operation)
                .assertNext(profile -> {
                    assertThat(profile.id()).isEqualTo(parent);
                    assertThat(profile.displayName("Colegio")).isEqualTo("Ana Pérez");
                })
                .verifyComplete();

        var request = server.takeRequest();
        assertThat(request.getPath()).isEqualTo("/api/v1/internal/notifications/users/auth/mobile/verify-parent");
        assertThat(request.getHeader("Authorization")).isEqualTo("Bearer test-service-token");
        assertThat(request.getHeader("X-Internal-Secret")).isNull();
        assertThat(request.getHeader("X-User-Role")).isNull();
        assertThat(request.getBody().readUtf8()).contains("\"dni\":\"12345678\"", "\"phone\":\"999888777\"");
        assertThat(server.getRequestCount()).isEqualTo(1);
    }

    @Test
    void mobileJwtIsNeverForwardedToTheKeycloakOnlyUserProfileApi() throws Exception {
        UUID parent = UUID.randomUUID();
        server.enqueue(new MockResponse().addHeader("Content-Type", "application/json")
                .setBody("{\"success\":true,\"data\":{\"id\":\"%s\",\"active\":true,\"roleCode\":\"PARENT\",\"tenantId\":\"%s\"}}".formatted(parent, UUID.randomUUID())));
        var jwt = org.springframework.security.oauth2.jwt.Jwt.withTokenValue(UUID.randomUUID().toString())
                .header("alg", "HS256").subject(parent.toString()).claim("scope", "mobile").build();
        var identity = new org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationToken(
                jwt, java.util.List.of(new org.springframework.security.core.authority.SimpleGrantedAuthority("ROLE_PARENT")));
        StepVerifier.create(client.getUserForAuthorization(parent).contextWrite(
                org.springframework.security.core.context.ReactiveSecurityContextHolder.withAuthentication(identity)))
                .expectNextMatches(profile -> profile.id().equals(parent)).verifyComplete();
        var request = server.takeRequest();
        assertThat(request.getPath()).isEqualTo("/api/v1/internal/notifications/users/parents/" + parent + "/authorization-context");
        assertThat(request.getHeader("X-Notifications-Context-Key")).isNull();
        assertThat(request.getHeader("Authorization")).isEqualTo("Bearer test-service-token");
        assertThat(request.getHeader("X-User-Id")).isNull();
    }

    @Test
    void parentContactRecheckUsesTheDedicatedContractWithoutForwardedUserHeaders() throws Exception {
        UUID parent = UUID.randomUUID();
        server.enqueue(new MockResponse().addHeader("Content-Type", "application/json")
                .setBody("{\"success\":true,\"data\":{\"id\":\"%s\",\"active\":true,\"roleCode\":\"PARENT\",\"tenantId\":\"%s\"}}"
                        .formatted(parent, UUID.randomUUID())));
        StepVerifier.create(client.getConversationContact(parent))
                .expectNextMatches(profile -> profile.id().equals(parent) && profile.active()
                        && "PARENT".equals(profile.role()) && profile.tenantId() != null).verifyComplete();
        var request = server.takeRequest();
        assertThat(request.getPath()).isEqualTo("/api/v1/internal/notifications/users/parents/" + parent + "/authorization-context");
        assertThat(request.getHeader("X-Notifications-Context-Key")).isNull();
        assertThat(request.getHeader("Authorization")).isEqualTo("Bearer test-service-token");
        assertThat(request.getHeader("X-User-Id")).isNull();
    }

    @Test
    void rejectedContextCredentialNeverFallsBackToAnUnprotectedLookup() {
        server.enqueue(new MockResponse().setResponseCode(401));
        StepVerifier.create(client.getUserForAuthorization(UUID.randomUUID()))
                .expectError(pe.edu.vallegrande.vgmsnotifications.domain.exception.DependencyFailureException.class)
                .verify();
        assertThat(server.getRequestCount()).isEqualTo(1);
    }

    @Test
    void providerCannotSubstituteAnotherParentIdentity() {
        server.enqueue(new MockResponse().addHeader("Content-Type", "application/json")
                .setBody("{\"success\":true,\"data\":{\"id\":\"%s\",\"active\":true,\"roleCode\":\"PARENT\"}}"
                        .formatted(UUID.randomUUID())));
        StepVerifier.create(client.getUserForAuthorization(UUID.randomUUID()))
                .expectError(pe.edu.vallegrande.vgmsnotifications.domain.exception.DependencyFailureException.class)
                .verify();
    }
}
