package pe.edu.vallegrande.vgmsnotifications.infrastructure.adapter.in.rest.controller;

import pe.edu.vallegrande.vgmsnotifications.infrastructure.adapter.in.rest.mapper.NotificationRestMapper;
import pe.edu.vallegrande.vgmsnotifications.domain.port.in.SendNotificationUseCase;
import pe.edu.vallegrande.vgmsnotifications.domain.model.result.NotificationHistoryResult;
import pe.edu.vallegrande.vgmsnotifications.domain.model.result.PageResult;
import pe.edu.vallegrande.vgmsnotifications.domain.model.command.SendNotificationCommand;
import pe.edu.vallegrande.vgmsnotifications.domain.model.result.NotificationDeliveryResult;
import pe.edu.vallegrande.vgmsnotifications.infrastructure.security.TestSecurityConfig;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.context.annotation.Import;
import org.springframework.boot.test.autoconfigure.web.reactive.WebFluxTest;
import org.springframework.http.MediaType;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.reactive.server.WebTestClient;
import reactor.core.publisher.Mono;

import java.util.List;
import java.util.UUID;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.Mockito.when;

@WebFluxTest(NotificationRest.class)
@Import(TestSecurityConfig.class)
class NotificationRestTest {

    @Autowired
    private WebTestClient webTestClient;

    @MockitoBean
    private SendNotificationUseCase sendService;

    @Test
    void shouldSendNotification() {
        NotificationDeliveryResult mockResponse = new NotificationDeliveryResult(UUID.randomUUID(), "SENT", "Notificación enviada correctamente");

        when(sendService.send(any(SendNotificationCommand.class))).thenReturn(Mono.just(mockResponse));

        webTestClient.post().uri("/api/v1/notifications/deliveries")
                .contentType(MediaType.APPLICATION_JSON)
                .bodyValue("""
                        {
                            "destinatarioId": "%s",
                            "canal": "web",
                            "tipo": "falta",
                            "mensaje": "Su hijo Juan ha falta hoy",
                            "prioridad": "normal"
                        }
                        """.formatted(UUID.randomUUID()))
                .exchange()
                .expectStatus().isCreated()
                .expectBody()
                .jsonPath("$.status").isEqualTo("SENT")
                .jsonPath("$.message").isEqualTo("Notificación enviada correctamente");
    }

    @Test
    void shouldReturn422WhenInvalidRequest() {
        webTestClient.post().uri("/api/v1/notifications/deliveries")
                .contentType(MediaType.APPLICATION_JSON)
                .bodyValue("""
                        {
                            "canal": "web"
                        }
                        """)
                .exchange()
                .expectStatus().isEqualTo(422);
    }

    @Test
    void shouldReturn422WhenMessageIsMissing() {
        webTestClient.post().uri("/api/v1/notifications/deliveries")
                .contentType(MediaType.APPLICATION_JSON)
                .bodyValue("""
                        {
                            "destinatarioId": "%s",
                            "canal": "web",
                            "tipo": "falta"
                        }
                        """.formatted(UUID.randomUUID()))
                .exchange()
                .expectStatus().isEqualTo(422);
    }

    @Test
    void shouldGetHistory() {
        PageResult<NotificationHistoryResult> mockResponse = new PageResult<>(
                List.of(new NotificationHistoryResult()), 0, 20, 1);

        when(sendService.getHistory(any(UUID.class), anyInt(), anyInt()))
                .thenReturn(Mono.just(mockResponse));

        UUID userId = UUID.randomUUID();
        clientFor(userId).get().uri("/api/v1/notifications/history/users/{userId}?page=0&size=20", userId)
                .exchange()
                .expectStatus().isOk()
                .expectBody()
                .jsonPath("$.number").isEqualTo(0)
                .jsonPath("$.size").isEqualTo(20)
                .jsonPath("$.totalElements").isEqualTo(1);
    }

    @Test
    void shouldGetHistoryWithDefaults() {
        PageResult<NotificationHistoryResult> mockResponse = new PageResult<>(
                List.of(), 0, 20, 0);

        when(sendService.getHistory(any(UUID.class), anyInt(), anyInt()))
                .thenReturn(Mono.just(mockResponse));

        UUID userId = UUID.randomUUID();
        clientFor(userId).get().uri("/api/v1/notifications/history/users/{userId}", userId)
                .exchange()
                .expectStatus().isOk();
    }

    @Test
    void cannotReadAnotherUsersHistoryByChangingPathParameter() {
        UUID authenticatedUser = UUID.randomUUID();
        UUID requestedUser = UUID.randomUUID();

        clientFor(authenticatedUser).get()
                .uri("/api/v1/notifications/history/users/{userId}", requestedUser)
                .exchange()
                .expectStatus().isForbidden();

        org.mockito.Mockito.verifyNoInteractions(sendService);
    }

    @Test
    void resolvesManagementRoleByHierarchyNotByTokenOrder() {
        PageResult<NotificationHistoryResult> mockResponse = new PageResult<>(List.of(), 0, 20, 0);
        when(sendService.getAllHistory(anyInt(), anyInt(), org.mockito.ArgumentMatchers.nullable(UUID.class), org.mockito.ArgumentMatchers.nullable(String.class)))
                .thenReturn(Mono.just(mockResponse));

        var authentication = new org.springframework.security.authentication.UsernamePasswordAuthenticationToken(
                UUID.randomUUID().toString(), null,
                List.of(new org.springframework.security.core.authority.SimpleGrantedAuthority("ROLE_OFFLINE_ACCESS"),
                        new org.springframework.security.core.authority.SimpleGrantedAuthority("ROLE_UMA_AUTHORIZATION"),
                        new org.springframework.security.core.authority.SimpleGrantedAuthority("ROLE_DIRECTOR")));

        webTestClient.mutateWith(
                        org.springframework.security.test.web.reactive.server.SecurityMockServerConfigurers
                                .mockAuthentication(authentication))
                .get().uri("/api/v1/notifications/history")
                .exchange()
                .expectStatus().isOk();

        org.mockito.Mockito.verify(sendService).getAllHistory(0, 20, null, "DIRECTOR");
    }

    private WebTestClient clientFor(UUID userId) {
        var authentication = new org.springframework.security.authentication.UsernamePasswordAuthenticationToken(
                userId.toString(), null,
                List.of(new org.springframework.security.core.authority.SimpleGrantedAuthority("ROLE_PARENT")));
        return webTestClient.mutateWith(
                org.springframework.security.test.web.reactive.server.SecurityMockServerConfigurers
                        .mockAuthentication(authentication));
    }
}
