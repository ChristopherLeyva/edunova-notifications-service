package pe.edu.vallegrande.vgmsnotifications.infrastructure.security;

import pe.edu.vallegrande.vgmsnotifications.domain.port.in.SendNotificationUseCase;
import pe.edu.vallegrande.vgmsnotifications.domain.model.command.SendNotificationCommand;
import pe.edu.vallegrande.vgmsnotifications.domain.model.result.NotificationDeliveryResult;
import pe.edu.vallegrande.vgmsnotifications.domain.port.in.AuthenticateMobileUseCase;
import pe.edu.vallegrande.vgmsnotifications.infrastructure.adapter.in.rest.controller.MobileAuthRest;
import pe.edu.vallegrande.vgmsnotifications.infrastructure.adapter.in.rest.controller.NotificationRest;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.reactive.WebFluxTest;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.reactive.server.WebTestClient;
import reactor.core.publisher.Mono;

import java.util.UUID;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.when;

@WebFluxTest(controllers = {NotificationRest.class, MobileAuthRest.class,
        pe.edu.vallegrande.vgmsnotifications.infrastructure.adapter.in.rest.controller.InternalMobileSessionRest.class})
@Import({SecurityConfig.class, pe.edu.vallegrande.vgmsnotifications.infrastructure.adapter.out.client.security.JwtEventPublisherClientAdapter.class, pe.edu.vallegrande.vgmsnotifications.infrastructure.adapter.in.rest.mapper.MobileRestMapper.class})
class SecurityConfigTest {
    private static final String INTERNAL_CREDENTIAL = UUID.randomUUID().toString();
    private static final String MOBILE_SIGNING_KEY = UUID.randomUUID().toString();

    @DynamicPropertySource
    static void securityProperties(DynamicPropertyRegistry registry) {
        registry.add("jwt.mobile-secret", () -> MOBILE_SIGNING_KEY);
        registry.add("internal-secret", () -> INTERNAL_CREDENTIAL);
    }


    @Autowired
    private WebTestClient webTestClient;

    @MockitoBean
    private pe.edu.vallegrande.vgmsnotifications.domain.model.BusinessErrors businessErrors;

    @MockitoBean
    private SendNotificationUseCase sendService;

    @MockitoBean
    private AuthenticateMobileUseCase mobileAuth;

    @MockitoBean
    private pe.edu.vallegrande.vgmsnotifications.domain.port.in.IntrospectMobileSessionUseCase introspection;

    @Test
    void introspectionRequiresInternalCredentialAndDisablesCaching() {
        var userId = UUID.randomUUID();
        when(introspection.introspect("header.payload.signature")).thenReturn(Mono.just(
                new pe.edu.vallegrande.vgmsnotifications.domain.model.result.MobileSessionIdentity(
                        userId, UUID.randomUUID(), UUID.randomUUID(), UUID.randomUUID(),
                        java.time.Instant.now().minusSeconds(1), java.time.Instant.now().plusSeconds(60), "PARENT")));
        webTestClient.post().uri("/api/v1/internal/mobile/session-introspections")
                .header("X-Internal-Request", "gateway").header("X-Internal-Secret", INTERNAL_CREDENTIAL)
                .contentType(MediaType.APPLICATION_JSON).bodyValue(java.util.Map.of("token", "header.payload.signature"))
                .exchange().expectStatus().isOk().expectHeader().valueEquals("Cache-Control", "no-store")
                .expectBody().jsonPath("$.userId").isEqualTo(userId.toString())
                .jsonPath("$.token").doesNotExist();
    }

    @Test
    void introspectionRejectsAnonymousWrongSecretAndInvalidBody() {
        webTestClient.post().uri("/api/v1/internal/mobile/session-introspections")
                .contentType(MediaType.APPLICATION_JSON).bodyValue(java.util.Map.of("token", "header.payload.signature"))
                .exchange().expectStatus().isUnauthorized();
        webTestClient.post().uri("/api/v1/internal/mobile/session-introspections")
                .header("X-Internal-Request", "gateway").header("X-Internal-Secret", "wrong-credential")
                .contentType(MediaType.APPLICATION_JSON).bodyValue(java.util.Map.of("token", "header.payload.signature"))
                .exchange().expectStatus().isUnauthorized();
        webTestClient.post().uri("/api/v1/internal/mobile/session-introspections")
                .header("X-Internal-Request", "gateway").header("X-Internal-Secret", INTERNAL_CREDENTIAL)
                .contentType(MediaType.APPLICATION_JSON).bodyValue(java.util.Map.of("token", "malformed"))
                .exchange().expectStatus().isEqualTo(422);
        org.mockito.Mockito.verifyNoInteractions(introspection);
    }

    @Test
    void sendNotificationWithoutTokenReturns401() {
        webTestClient.post().uri("/api/v1/notifications/deliveries")
                .contentType(MediaType.APPLICATION_JSON)
                .bodyValue("""
                        {
                            "destinatarioId": "11111111-1111-1111-1111-111111111111",
                            "canal": "web",
                            "tipo": "falta",
                            "mensaje": "Su hijo Juan ha falta hoy",
                            "prioridad": "normal"
                        }
                        """)
                .exchange()
                .expectStatus().isUnauthorized();
    }

    @Test
    void sendNotificationWithGatewayTrustHeaderIsAccepted() {
        NotificationDeliveryResult mockResponse = new NotificationDeliveryResult(UUID.randomUUID(), "SENT", "Notificación enviada correctamente");
        when(sendService.send(any(SendNotificationCommand.class))).thenReturn(Mono.just(mockResponse));

        webTestClient.post().uri("/api/v1/notifications/deliveries")
                .header("X-Internal-Request", "gateway")
                .header("X-Internal-Secret", INTERNAL_CREDENTIAL)
                .contentType(MediaType.APPLICATION_JSON)
                .bodyValue("""
                        {
                            "destinatarioId": "11111111-1111-1111-1111-111111111111",
                            "canal": "web",
                            "tipo": "falta",
                            "mensaje": "Su hijo Juan ha falta hoy",
                            "prioridad": "normal"
                        }
                        """)
                .exchange()
                .expectStatus().isCreated()
                .expectBody()
                .jsonPath("$.status").isEqualTo("SENT");
    }

    @Test
    void mobileAccessRequestIsPublic() {
        when(mobileAuth.requestAccess(any(), any(), any(), any(), any()))
                .thenReturn(Mono.just(new pe.edu.vallegrande.vgmsnotifications.domain.model.MobileAccess()));

        webTestClient.post().uri("/api/v1/mobile/auth/access-requests")
                .contentType(MediaType.APPLICATION_JSON)
                .bodyValue("""
                        {
                            "phoneNumber": "+51999888777",
                            "dni": "12345678",
                            "deviceName": "Android",
                            "deviceId": "test-device-1",
                            "platform": "android"
                        }
                        """)
                .exchange()
                .expectStatus().isCreated();
    }

    @Test
    void mobileAccessStatusAcceptsRequestProofWithoutAnExistingSession() {
        var request = new pe.edu.vallegrande.vgmsnotifications.domain.model.MobileAccess();
        when(mobileAuth.getAccessStatus(any(), any())).thenReturn(Mono.just(request));

        webTestClient.get().uri("/api/v1/mobile/auth/access-requests/{id}/status", UUID.randomUUID())
                .header("X-Mobile-Access-Proof", "x".repeat(43))
                .exchange()
                .expectStatus().isOk();
    }
    @Test
    void staffAndTechnicalRolesCannotAcknowledgeOnBehalfOfGuardians() {
        for (String role : new String[]{"ADMIN", "DIRECTOR", "COORDINATOR", "SECRETARY", "DEVELOPER", "TEACHER", "AUXILIARY"}) {
            webTestClient.mutateWith(org.springframework.security.test.web.reactive.server.SecurityMockServerConfigurers.mockUser().roles(role))
                    .post().uri("/api/v1/notifications/acknowledgments/" + UUID.randomUUID() + "/confirm")
                    .exchange().expectStatus().isForbidden();
        }
    }

    @Test
    void technicalRoleCannotMutateConversationMessages() {
        webTestClient.mutateWith(org.springframework.security.test.web.reactive.server.SecurityMockServerConfigurers.mockUser().roles("DEVELOPER"))
                .put().uri("/api/v1/notifications/conversations/" + UUID.randomUUID() + "/read")
                .exchange().expectStatus().isForbidden();
    }
}
