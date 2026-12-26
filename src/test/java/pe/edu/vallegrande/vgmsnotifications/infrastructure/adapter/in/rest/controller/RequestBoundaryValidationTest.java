package pe.edu.vallegrande.vgmsnotifications.infrastructure.adapter.in.rest.controller;

import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.http.MediaType;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.context.ReactiveSecurityContextHolder;
import org.springframework.test.web.reactive.server.WebTestClient;
import pe.edu.vallegrande.vgmsnotifications.domain.model.result.NotificationDeliveryResult;
import pe.edu.vallegrande.vgmsnotifications.domain.port.in.AcknowledgeNotificationUseCase;
import pe.edu.vallegrande.vgmsnotifications.domain.port.in.SendNotificationUseCase;
import pe.edu.vallegrande.vgmsnotifications.infrastructure.exception.GlobalExceptionHandler;
import reactor.core.publisher.Mono;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.argThat;
import static org.mockito.Mockito.*;

class RequestBoundaryValidationTest {
    private final AcknowledgeNotificationUseCase acknowledgments = mock(AcknowledgeNotificationUseCase.class);
    private final UUID userId = UUID.randomUUID();
    private final UUID notificationId = UUID.randomUUID();
    private final WebTestClient acknowledgmentClient = WebTestClient
            .bindToController(new AcknowledgmentRest(acknowledgments, null, null))
            .controllerAdvice(new GlobalExceptionHandler())
            .webFilter((exchange, chain) -> chain.filter(exchange).contextWrite(
                    ReactiveSecurityContextHolder.withAuthentication(
                            UsernamePasswordAuthenticationToken.authenticated(userId.toString(), null, java.util.List.of()))))
            .build();
    private final SendNotificationUseCase service = mock(SendNotificationUseCase.class);
    private final WebTestClient client = WebTestClient.bindToController(new NotificationRest(service))
            .controllerAdvice(new GlobalExceptionHandler()).build();

    @ParameterizedTest
    @ValueSource(strings = {"has spaces", "<script>", "notice;DROP", "../private", "évento", "1notice"})
    void invalidNotificationTypesAreRejectedBeforeTheUseCase(String type) {
        client.post().uri("/api/v1/notifications/deliveries").contentType(MediaType.APPLICATION_JSON)
                .bodyValue(java.util.Map.of("destinatarioId", UUID.randomUUID(), "tipo", type,
                        "mensaje", "Aviso de prueba", "canal", "web"))
                .exchange().expectStatus().isEqualTo(422).expectBody()
                .jsonPath("$.path").doesNotExist()
                .jsonPath("$.fieldErrors[0].field").isEqualTo("tipo");
        verifyNoInteractions(service);
    }

    @ParameterizedTest
    @ValueSource(strings = {"falta", "tardanza", "comunicado", "general", "ATTENDANCE_ABSENCE", "notice-v2"})
    void notificationTypeIdentifiersPreserveExistingContracts(String type) {
        var request = new pe.edu.vallegrande.vgmsnotifications.infrastructure.adapter.in.rest.dto.request.SendRequest();
        request.setNotificationType(type);
        try (var factory = jakarta.validation.Validation.buildDefaultValidatorFactory()) {
            org.assertj.core.api.Assertions.assertThat(factory.getValidator().validateProperty(request, "notificationType")).isEmpty();
        }
    }

    @ParameterizedTest
    @ValueSource(strings = {"{}", "{\"userId\":null}", "{\"userId\":\"00000000-0000-0000-0000-000000000000\"}"})
    void confirmationRejectsMissingOrNilUserId(String body) {
        acknowledgmentClient.post().uri("/api/v1/notifications/acknowledgments/{id}/confirm", notificationId)
                .contentType(MediaType.APPLICATION_JSON).bodyValue(body)
                .exchange().expectStatus().isEqualTo(422)
                .expectBody().jsonPath("$.fieldErrors[0].field").isEqualTo("userId");
        verifyNoInteractions(acknowledgments);
    }

    @Test
    void confirmationRejectsMalformedUserId() {
        acknowledgmentClient.post().uri("/api/v1/notifications/acknowledgments/{id}/confirm", notificationId)
                .contentType(MediaType.APPLICATION_JSON).bodyValue("{\"userId\":\"invalid\"}")
                .exchange().expectStatus().isBadRequest();
        verifyNoInteractions(acknowledgments);
    }

    @Test
    void confirmationAcceptsTheAuthenticatedUserId() {
        when(acknowledgments.acknowledge(notificationId, userId)).thenReturn(Mono.empty());
        acknowledgmentClient.post().uri("/api/v1/notifications/acknowledgments/{id}/confirm", notificationId)
                .contentType(MediaType.APPLICATION_JSON).bodyValue(java.util.Map.of("userId", userId))
                .exchange().expectStatus().isOk()
                .expectBody().jsonPath("$.status").isEqualTo("confirmed");
        verify(acknowledgments).acknowledge(notificationId, userId);
    }

    @ParameterizedTest
    @ValueSource(strings = {"page=-1", "page=1000001", "size=0", "size=-1", "size=101"})
    void invalidPaginationIsRejectedBeforeAuthorizationOrPersistence(String query) {
        client.get().uri("/api/v1/notifications/history?" + query).exchange().expectStatus().isEqualTo(422)
                .expectBody().jsonPath("$.fieldErrors[0].field").isEqualTo(query.split("=")[0]);
        verifyNoInteractions(service);
    }

    @ParameterizedTest
    @ValueSource(strings = {"studentId", "senderUserId"})
    void optionalIdentifiersRejectTheNilUuid(String field) {
        client.post().uri("/api/v1/notifications/deliveries").contentType(MediaType.APPLICATION_JSON)
                .bodyValue("{\"destinatarioId\":\"" + UUID.randomUUID() + "\",\"tipo\":\"general\",\"mensaje\":\"Aviso\",\"canal\":\"web\",\""
                        + field + "\":\"00000000-0000-0000-0000-000000000000\"}")
                .exchange().expectStatus().isEqualTo(422).expectBody()
                .jsonPath("$.fieldErrors[0].field").isEqualTo(field);
        verifyNoInteractions(service);
    }

    @ParameterizedTest
    @ValueSource(strings = {"", ",\"studentId\":null"})
    void acceptsANotificationWithoutStudentAssociation(String studentField) {
        when(service.send(any())).thenReturn(Mono.just(new NotificationDeliveryResult(UUID.randomUUID(), "SENT", "ok")));
        client.post().uri("/api/v1/notifications/deliveries").contentType(MediaType.APPLICATION_JSON)
                .bodyValue(sendBody(studentField))
                .exchange().expectStatus().isCreated();
        verify(service).send(argThat(command -> command.getStudentId() == null));
    }

    @Test
    void rejectsInvalidStudentIdSyntaxBeforeDelegating() {
        client.post().uri("/api/v1/notifications/deliveries").contentType(MediaType.APPLICATION_JSON)
                .bodyValue(sendBody(",\"studentId\":\"invalid\""))
                .exchange().expectStatus().isBadRequest();
        verifyNoInteractions(service);
    }

    @Test
    void passesTheProvidedStudentIdToTheUseCase() {
        UUID studentId = UUID.randomUUID();
        when(service.send(any())).thenReturn(Mono.just(new NotificationDeliveryResult(UUID.randomUUID(), "SENT", "ok")));
        client.post().uri("/api/v1/notifications/deliveries").contentType(MediaType.APPLICATION_JSON)
                .bodyValue(sendBody(",\"studentId\":\"" + studentId + "\""))
                .exchange().expectStatus().isCreated();
        verify(service).send(argThat(command -> studentId.equals(command.getStudentId())));
    }

    private static String sendBody(String extraFields) {
        return "{\"destinatarioId\":\"" + UUID.randomUUID()
                + "\",\"tipo\":\"general\",\"mensaje\":\"Aviso\",\"canal\":\"web\"" + extraFields + "}";
    }
}
