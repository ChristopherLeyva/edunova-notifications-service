package pe.edu.vallegrande.vgmsnotifications.infrastructure.adapter.out.client;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.*;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.NullSource;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.http.HttpStatus;
import org.springframework.web.reactive.function.client.ClientResponse;
import org.springframework.web.reactive.function.client.WebClient;
import pe.edu.vallegrande.vgmsnotifications.domain.exception.DependencyFailureException;
import pe.edu.vallegrande.vgmsnotifications.domain.port.out.CallerClientPort;
import pe.edu.vallegrande.vgmsnotifications.infrastructure.adapter.out.client.institution.InstitutionClientAdapter;
import pe.edu.vallegrande.vgmsnotifications.infrastructure.adapter.out.client.institution.dto.InstitutionResponse;
import pe.edu.vallegrande.vgmsnotifications.infrastructure.adapter.out.client.institution.mapper.InstitutionMapper;
import pe.edu.vallegrande.vgmsnotifications.infrastructure.adapter.out.client.user.UserClientAdapter;
import reactor.core.publisher.Mono;
import reactor.test.StepVerifier;

class ConversationProviderBoundaryTest {
    private final UUID school = UUID.randomUUID(), parent = UUID.randomUUID(), child = UUID.randomUUID();

    private CallerClientPort caller() {
        var caller = mock(CallerClientPort.class);
        when(caller.resolveWithTenant()).thenReturn(Mono.just(new CallerClientPort.Caller(parent, "TEACHER", school.toString())));
        return caller;
    }

    private ClientResponse response(String body) {
        return ClientResponse.create(HttpStatus.OK).header("Content-Type", "application/json").body(body).build();
    }

    @Test
    void institutionContractPreservesBrandingAndForwardsVerifiedIdentity() {
        var client = new InstitutionClientAdapter(WebClient.builder().exchangeFunction(request -> {
            assertThat(request.url().getPath()).isEqualTo("/api/v1/internal/notifications/institutions/" + school);
            assertThat(request.headers().getFirst("Authorization")).isEqualTo("Bearer test-service-token");
            return Mono.just(response("""
                    {"success":true,"data":{"id":"%s","code":"SCHOOL","name":"Colegio Norte",
                    "logoUrl":"https://images.example.test/logo.png","provincia":"Cañete","distrito":"San Vicente","active":true}}
                    """.formatted(school)));
        }), "http://institution.example.test", pe.edu.vallegrande.vgmsnotifications.infrastructure.adapter.out.client.ServiceIdentityFixture.configured());
        StepVerifier.create(client.getInstitution(school)).assertNext(value -> {
            assertThat(value.name()).isEqualTo("Colegio Norte");
            assertThat(value.logoUrl()).isEqualTo("https://images.example.test/logo.png");
            assertThat(value.province()).isEqualTo("Cañete");
            assertThat(value.active()).isTrue();
        }).verifyComplete();
    }

    @Test
    void invalidInstitutionEnvelopesCannotSupplyAnotherSchoolBranding() {
        for (String body : List.of("{}", "{\"success\":true}",
                "{\"success\":true,\"data\":{\"id\":\"" + UUID.randomUUID() + "\",\"name\":\"Otra\"}}",
                "{\"success\":true,\"data\":{\"id\":\"" + school + "\"}}",
                "{\"success\":true,\"data\":{\"id\":\"" + school + "\",\"name\":\" \"}}")) {
            var client = new InstitutionClientAdapter(WebClient.builder().exchangeFunction(request -> Mono.just(response(body))), "http://institution.example.test", pe.edu.vallegrande.vgmsnotifications.infrastructure.adapter.out.client.ServiceIdentityFixture.configured());
            StepVerifier.create(client.getInstitution(school)).expectError(DependencyFailureException.class).verify();
        }
    }

    @ParameterizedTest
    @NullSource
    @ValueSource(strings = {"", "javascript:alert(1)", "file:///private/logo.png", "ftp://images.example.test/logo.png", "http://[broken"})
    void invalidLogoDoesNotBecomeAnInventedInstitutionLogo(String logo) {
        var value = InstitutionMapper.toDomain(new InstitutionResponse(school, "SCHOOL", "Colegio", logo,
                null, null, null, null, null, null));
        assertThat(value.logoUrl()).isNull();
        assertThat(value.active()).isFalse();
        assertThat(value.name()).isEqualTo("Colegio");
    }

    @Test
    void userDirectoryAndFamilyLinksUseRealEnvelopesAndScopedHeaders() {
        String contact = "{\"id\":\"" + parent + "\",\"firstName\":\"Ana\",\"lastName\":\"Pérez\","
                + "\"roleCode\":\"PARENT\",\"tenantId\":\"" + school + "\",\"active\":true}";
        String link = "{\"parentId\":\"" + parent + "\",\"studentId\":\"" + child
                + "\",\"status\":\"CREATED\",\"isPrimary\":true,\"kinshipType\":\"MOTHER\"}";
        var client = new UserClientAdapter(WebClient.builder().exchangeFunction(request -> {
            String path = request.url().getPath();
            boolean identity = path.equals("/api/v1/internal/notifications/users/" + parent);
            assertThat(request.headers().getFirst("Authorization")).isEqualTo("Bearer test-service-token");
            assertThat(request.headers()).doesNotContainKeys("X-User-Id", "X-User-Role", "X-Tenant-Id", "X-Internal-Secret");
            String data = identity ? contact : path.equals("/api/v1/internal/notifications/users") ? "[" + contact + "]" : "[" + link + "]";
            return Mono.just(response("{\"success\":true,\"data\":" + data + "}"));
        }), "http://user.example.test", pe.edu.vallegrande.vgmsnotifications.infrastructure.adapter.out.client.ServiceIdentityFixture.configured());
        StepVerifier.create(client.getConversationContact(parent).contextWrite(ctx -> ctx.put(pe.edu.vallegrande.vgmsnotifications.infrastructure.security.RequestTenant.KEY, school))).assertNext(person -> {
            assertThat(person.fullName()).isEqualTo("Ana Pérez");
            assertThat(person.gender()).isNull();
        }).verifyComplete();
        StepVerifier.create(client.getConversationDirectoryUsers()).assertNext(values -> assertThat(values).hasSize(1)).verifyComplete();
        StepVerifier.create(client.getConversationDirectoryLinks()).assertNext(values -> {
            assertThat(values.get(0).studentId()).isEqualTo(child);
            assertThat(values.get(0).primary()).isTrue();
            assertThat(values.get(0).approved()).isTrue();
        }).verifyComplete();
        StepVerifier.create(client.getConversationChildren(parent)).assertNext(values -> assertThat(values).hasSize(1)).verifyComplete();
    }

    @Test
    void legacyRoleAndMissingRoleRemainExplicitInsteadOfBeingInferredFromNames() {
        for (String role : List.of("\"role\":\"parent\"", "\"role\":null")) {
            var client = new UserClientAdapter(WebClient.builder().exchangeFunction(request -> Mono.just(response(
                    "{\"success\":true,\"data\":{\"id\":\"" + parent + "\",\"firstName\":\"Ana\","
                            + role + "}}"))), "http://user.example.test", pe.edu.vallegrande.vgmsnotifications.infrastructure.adapter.out.client.ServiceIdentityFixture.configured());
            StepVerifier.create(client.getConversationContact(parent).contextWrite(ctx -> ctx.put(pe.edu.vallegrande.vgmsnotifications.infrastructure.security.RequestTenant.KEY, school))).assertNext(value -> {
                assertThat(value.role()).isEqualTo(role.contains("parent") ? "PARENT" : "USER");
                assertThat(value.gender()).isNull();
                assertThat(value.active()).isFalse();
            }).verifyComplete();
        }
    }
}
