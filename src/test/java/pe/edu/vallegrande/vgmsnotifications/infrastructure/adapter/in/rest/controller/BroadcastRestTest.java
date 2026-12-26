package pe.edu.vallegrande.vgmsnotifications.infrastructure.adapter.in.rest.controller;

import pe.edu.vallegrande.vgmsnotifications.domain.port.in.SendBroadcastUseCase;
import pe.edu.vallegrande.vgmsnotifications.domain.model.BroadcastMessage;
import pe.edu.vallegrande.vgmsnotifications.domain.model.BusinessErrors;
import pe.edu.vallegrande.vgmsnotifications.domain.port.out.CallerClientPort.Caller;
import pe.edu.vallegrande.vgmsnotifications.infrastructure.security.TestSecurityConfig;
import pe.edu.vallegrande.vgmsnotifications.infrastructure.security.NotificationsAccessPolicy;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.reactive.WebFluxTest;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.reactive.server.WebTestClient;
import reactor.core.publisher.Mono;

import java.time.LocalDateTime;
import java.util.List;
import java.util.UUID;

import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.when;

@WebFluxTest(BroadcastRest.class)
@org.springframework.boot.test.autoconfigure.web.reactive.AutoConfigureWebTestClient(timeout = "30s")
@Import(TestSecurityConfig.class)
class BroadcastRestTest {

    @Autowired
    private WebTestClient webTestClient;

    @MockitoBean
    private SendBroadcastUseCase broadcastService;

    @MockitoBean
    private NotificationsAccessPolicy accessPolicy;

    private final UUID senderUserId = UUID.randomUUID();
    private final Caller actor = new Caller(senderUserId, "DIRECTOR", UUID.randomUUID().toString());

    @org.junit.jupiter.api.BeforeEach
    void allowManagerForControllerTests() {
        when(accessPolicy.requireSender()).thenReturn(Mono.just(actor));
        when(accessPolicy.requireRecipientReader()).thenReturn(Mono.just(actor));
    }

    @Test
    void shouldSendBroadcast() {
        BroadcastMessage audit = BroadcastMessage.create(java.util.UUID.randomUUID(), "DIRECTOR", "CUSTOM", "general", 0,
                java.util.UUID.randomUUID(), java.time.LocalDateTime.now());
        audit.setId(UUID.randomUUID());
        audit.setSenderUserId(senderUserId);
        audit.setSegmentType("CUSTOM");
        audit.setNotificationType("comunicado");
        audit.setRecipientCount(2);
        audit.markSent(null, LocalDateTime.now(java.time.ZoneId.of("America/Lima")));

        when(broadcastService.sendBroadcast(anyList(), eq("comunicado"), eq("Reunión de mañana a las 8am"),
                        eq("Reunión mañana a las 8am"), eq("normal"), eq(senderUserId), eq("CUSTOM"), eq(actor), isNull(), isNull(), isNull()))
                .thenReturn(Mono.just(audit));

        webTestClient.post().uri("/api/v1/notifications/broadcasts")
                .contentType(MediaType.APPLICATION_JSON)
                .bodyValue("""
                        {
                            "destinatariosIds": ["%s", "%s"],
                            "tipo": "comunicado",
                            "titulo": "Reunión de mañana a las 8am",
                            "mensaje": "Reunión mañana a las 8am",
                            "prioridad": "normal",
                            "senderUserId": "%s",
                            "segmentType": "CUSTOM"
                        }
                        """.formatted(UUID.randomUUID(), UUID.randomUUID(), senderUserId))
                .exchange()
                .expectStatus().isCreated()
                .expectBody()
                .jsonPath("$.status").isEqualTo("SENT")
                .jsonPath("$.tipo").isEqualTo("comunicado")
                .jsonPath("$.recipientCount").isEqualTo(2);
    }

    @Test
    void returnsForbiddenWhenTheUseCaseRejectsTheRequestedSender() {
        UUID requestedSenderId = UUID.randomUUID();
        when(broadcastService.sendBroadcast(anyList(), eq("comunicado"), isNull(), eq("Aviso"),
                isNull(), eq(requestedSenderId), isNull(), eq(actor), isNull(), isNull(), isNull()))
                .thenReturn(Mono.error(new BusinessErrors().forbidden("Solo puedes enviar avisos con tu propia identidad")));

        webTestClient.post().uri("/api/v1/notifications/broadcasts")
                .contentType(MediaType.APPLICATION_JSON)
                .bodyValue("""
                        {"destinatariosIds":["%s"],"tipo":"comunicado","mensaje":"Aviso","senderUserId":"%s"}
                        """.formatted(UUID.randomUUID(), requestedSenderId))
                .exchange()
                .expectStatus().isForbidden();
    }

    @Test
    void shouldReturn422WhenBroadcastMissingFields() {
        webTestClient.post().uri("/api/v1/notifications/broadcasts")
                .contentType(MediaType.APPLICATION_JSON)
                .bodyValue("""
                        {
                            "tipo": "comunicado"
                        }
                        """)
                .exchange()
                .expectStatus().isEqualTo(422);
    }

    @Test
    void deniedRecipientReadDoesNotInvokeTheUseCase() {
        when(accessPolicy.requireRecipientReader()).thenReturn(Mono.error(
                new BusinessErrors().forbidden("No tiene permiso para consultar destinatarios")));

        webTestClient.get().uri("/api/v1/notifications/broadcasts/recipients?segment=all")
                .exchange().expectStatus().isForbidden();

        org.mockito.Mockito.verifyNoInteractions(broadcastService);
        org.mockito.Mockito.verify(accessPolicy, org.mockito.Mockito.never()).requireSender();
    }

    @Test
    void shouldResolveRecipients() {
        when(broadcastService.getRecipients("all", null, null))
                .thenReturn(Mono.just(List.of(UUID.randomUUID(), UUID.randomUUID())));

        webTestClient.get().uri("/api/v1/notifications/broadcasts/recipients?segment=all")
                .exchange()
                .expectStatus().isOk()
                .expectBody()
                .jsonPath("$.total").isEqualTo(2)
                .jsonPath("$.segmentType").isEqualTo("all");
    }

    @Test
    void shouldResolveRecipientsByGrade() {
        when(broadcastService.getRecipients("grade", 1, null))
                .thenReturn(Mono.just(List.of(UUID.randomUUID())));

        webTestClient.get().uri("/api/v1/notifications/broadcasts/recipients?segment=grade&gradeId=1")
                .exchange()
                .expectStatus().isOk()
                .expectBody()
                .jsonPath("$.total").isEqualTo(1);
    }
    @org.junit.jupiter.params.ParameterizedTest
    @org.junit.jupiter.params.provider.ValueSource(strings = {
            "segment=unknown", "segment=grade&gradeId=0", "segment=section&gradeId=1&sectionId=-1"
    })
    void rejectsInvalidRecipientFilters(String query) {
        webTestClient.get().uri("/api/v1/notifications/broadcasts/recipients?" + query)
                .exchange().expectStatus().isEqualTo(422);
        org.mockito.Mockito.verifyNoInteractions(broadcastService);
    }
}
