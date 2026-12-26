package pe.edu.vallegrande.vgmsnotifications.infrastructure.adapter.in.rest.controller;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.when;

import java.util.Map;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.reactive.WebFluxTest;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.reactive.server.WebTestClient;
import pe.edu.vallegrande.vgmsnotifications.domain.port.in.ProcessNotificationEventUseCase;
import pe.edu.vallegrande.vgmsnotifications.domain.model.NotificationEvent;
import pe.edu.vallegrande.vgmsnotifications.infrastructure.security.GatewayTrustWebFilter;
import pe.edu.vallegrande.vgmsnotifications.infrastructure.security.TenantClaimWebFilter;
import pe.edu.vallegrande.vgmsnotifications.infrastructure.adapter.in.rest.mapper.NotificationEventRestMapper;
import pe.edu.vallegrande.vgmsnotifications.infrastructure.security.TestSecurityConfig;
import pe.edu.vallegrande.vgmsnotifications.infrastructure.security.NotificationsAccessPolicy;
import reactor.core.publisher.Flux;
import reactor.core.publisher.Mono;

@WebFluxTest(NotificationEventRest.class)
@Import({TestSecurityConfig.class, NotificationEventRestMapper.class,
        ProcessNotificationEventUseCase.class, GatewayTrustWebFilter.class, TenantClaimWebFilter.class})
class NotificationEventRestTest {

    @Autowired
    private WebTestClient client;

    @MockitoBean
    private ProcessNotificationEventUseCase useCase;

    @MockitoBean
    private NotificationsAccessPolicy accessPolicy;

    @Test
    void ingestsTypedEventWithoutExposingTheDomainModel() {
        when(useCase.ingestEvent(eq("ATTENDANCE_RECORDED"), eq("attendance"), any(pe.edu.vallegrande.vgmsnotifications.domain.model.command.EventPayload.class), org.mockito.ArgumentMatchers.isNull()))
                .thenReturn(Mono.empty());
        client.post().uri("/api/v1/notifications/events")
                .contentType(MediaType.APPLICATION_JSON)
                .bodyValue("""
                        {"eventType":"ATTENDANCE_RECORDED","sourceService":"attendance","payload":{"studentId":"12345678-1234-4234-8234-123456789abc","attendanceId":1}}
                        """)
                .exchange().expectStatus().isAccepted()
                .expectBody().jsonPath("$.status").isEqualTo("accepted");
    }

    @Test
    void rejectsMissingEventFieldsAtTheRestBoundary() {
        client.post().uri("/api/v1/notifications/events")
                .contentType(MediaType.APPLICATION_JSON)
                .bodyValue("{\"payload\":{}}")
                .exchange().expectStatus().isEqualTo(422);
    }

    @Test
    void mapsListedEventsToResponseDtos() {
        when(accessPolicy.requireManager()).thenReturn(Mono.just(
                new pe.edu.vallegrande.vgmsnotifications.domain.port.out.CallerClientPort.Caller(
                        UUID.randomUUID(), "DIRECTOR", UUID.randomUUID().toString())));
        NotificationEvent event = new NotificationEvent();
        event.setId(UUID.randomUUID());
        event.setEventType("ATTENDANCE_RECORDED");
        event.restoreProgress(null, null, null, null, null, "SQL failure on private_table");
        when(useCase.listAuthorizedEvents(org.mockito.ArgumentMatchers.any(pe.edu.vallegrande.vgmsnotifications.domain.vo.ListWindow.class))).thenReturn(Flux.just(event));

        client.get().uri("/api/v1/notifications/events").exchange()
                .expectStatus().isOk().expectBody()
                .jsonPath("$[0].id").isEqualTo(event.getId().toString())
                .jsonPath("$[0].eventType").isEqualTo("ATTENDANCE_RECORDED")
                .jsonPath("$[0].errorMessage").isEqualTo("No se pudo procesar el evento");
        org.mockito.Mockito.verify(useCase).listAuthorizedEvents(pe.edu.vallegrande.vgmsnotifications.domain.vo.ListWindow.defaults());
    }

    @Test
    void forwardsTheRequestedWindowToTheUseCase() {
        when(accessPolicy.requireManager()).thenReturn(Mono.just(
                new pe.edu.vallegrande.vgmsnotifications.domain.port.out.CallerClientPort.Caller(
                        UUID.randomUUID(), "DIRECTOR", UUID.randomUUID().toString())));
        when(useCase.listAuthorizedEvents(org.mockito.ArgumentMatchers.any(pe.edu.vallegrande.vgmsnotifications.domain.vo.ListWindow.class))).thenReturn(Flux.empty());

        client.get().uri("/api/v1/notifications/events?limit=10&offset=20").exchange().expectStatus().isOk();
        org.mockito.Mockito.verify(useCase).listAuthorizedEvents(new pe.edu.vallegrande.vgmsnotifications.domain.vo.ListWindow(10, 20));
    }
}
