package pe.edu.vallegrande.vgmsnotifications.infrastructure.adapter.in.rest.controller;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.mockito.ArgumentCaptor;
import pe.edu.vallegrande.vgmsnotifications.domain.model.Conversation;
import pe.edu.vallegrande.vgmsnotifications.domain.model.ConversationMessage;
import pe.edu.vallegrande.vgmsnotifications.domain.port.in.ManageConversationsUseCase;
import pe.edu.vallegrande.vgmsnotifications.infrastructure.adapter.in.rest.dto.request.ConversationCreateRequest;
import pe.edu.vallegrande.vgmsnotifications.infrastructure.adapter.in.rest.dto.request.ConversationMessageRequest;
import pe.edu.vallegrande.vgmsnotifications.infrastructure.adapter.in.rest.dto.response.ConversationMessageResponse;
import pe.edu.vallegrande.vgmsnotifications.infrastructure.adapter.in.rest.dto.response.ConversationResponse;
import pe.edu.vallegrande.vgmsnotifications.infrastructure.adapter.in.rest.mapper.ConversationRestMapper;
import reactor.core.publisher.Flux;
import reactor.core.publisher.Mono;
import reactor.test.StepVerifier;

class ConversationControllerTest {

    private static final UUID PIN_ACTOR = UUID.randomUUID();
    private final ManageConversationsUseCase useCase = mock(ManageConversationsUseCase.class);
    private final ConversationRestMapper mapper = new ConversationRestMapper();
    private final ConversationRest controller = new ConversationRest(useCase, mapper);

    @Test
    void protectedIdOperationsRejectMissingActorBeforeDelegation() {
        UUID id = UUID.randomUUID();
        var pin = new pe.edu.vallegrande.vgmsnotifications.infrastructure.adapter.in.rest.dto.request.ConversationPinRequest();
        pin.setPinned(true);
        for (var operation : List.of(controller.get(null, id), controller.pin(null, id, pin), controller.delete(null, id))) {
            StepVerifier.create(operation).expectError(
                    pe.edu.vallegrande.vgmsnotifications.domain.exception.UnauthenticatedException.class).verify();
        }
        org.mockito.Mockito.verifyNoInteractions(useCase);
    }

    @Test
    void protectedIdOperationsPropagateTheAuthenticatedActor() {
        UUID id = UUID.randomUUID(), actor = UUID.randomUUID();
        var pin = new pe.edu.vallegrande.vgmsnotifications.infrastructure.adapter.in.rest.dto.request.ConversationPinRequest();
        pin.setPinned(true);
        when(useCase.getConversation(id, actor)).thenReturn(Mono.empty());
        when(useCase.pinConversation(id, true, actor)).thenReturn(Mono.empty());
        when(useCase.deleteConversation(id, actor)).thenReturn(Mono.empty());
        StepVerifier.create(controller.get(null, id).contextWrite(authenticatedAs(actor))).verifyComplete();
        StepVerifier.create(controller.pin(null, id, pin).contextWrite(authenticatedAs(actor))).verifyComplete();
        StepVerifier.create(controller.delete(null, id).contextWrite(authenticatedAs(actor))).verifyComplete();
        org.mockito.Mockito.verify(useCase).getConversation(id, actor);
        org.mockito.Mockito.verify(useCase).pinConversation(id, true, actor);
        org.mockito.Mockito.verify(useCase).deleteConversation(id, actor);
    }

    @Test
    void rejectsMalformedUserIdBeforeCallingTheUseCase() {
        var client = org.springframework.test.web.reactive.server.WebTestClient.bindToController(controller)
                .build();
        client.get().uri("/api/v1/notifications/conversations?userId=invalid")
                .exchange().expectStatus().isBadRequest();

        org.mockito.Mockito.verifyNoInteractions(useCase);
    }

    @ParameterizedTest
    @ValueSource(strings = {
            "/api/v1/notifications/conversations?userId=00000000-0000-0000-0000-000000000000",
            "/api/v1/notifications/conversations/00000000-0000-0000-0000-000000000000/messages",
            "/api/v1/notifications/conversations/00000000-0000-0000-0000-000000000000/read?userId=11111111-1111-1111-1111-111111111111",
            "/api/v1/notifications/conversations/11111111-1111-1111-1111-111111111111/read?userId=00000000-0000-0000-0000-000000000000",
            "/api/v1/notifications/conversations?userId=11111111-1111-1111-1111-111111111111&deleted=yes",
            "/api/v1/notifications/conversations/11111111-1111-1111-1111-111111111111/messages?deleted=1"
    })
    void invalidConversationParametersNeverReachTheUseCase(String uri) {
        var client = org.springframework.test.web.reactive.server.WebTestClient.bindToController(controller)
                .controllerAdvice(new pe.edu.vallegrande.vgmsnotifications.infrastructure.exception.GlobalExceptionHandler())
                .build();
        var method = uri.contains("/read?") ? org.springframework.http.HttpMethod.PUT : org.springframework.http.HttpMethod.GET;
        client.method(method).uri(uri).exchange().expectStatus().isEqualTo(422);
        org.mockito.Mockito.verifyNoInteractions(useCase);
    }

    @ParameterizedTest
    @ValueSource(strings = {"", "?deleted=false", "?deleted=true"})
    void validMessageFlagsPreserveTheExistingRoutes(String query) {
        UUID id = UUID.randomUUID();
        UUID actor = UUID.randomUUID();
        boolean deleted = query.equals("?deleted=true");
        when(useCase.listMessages(id, actor, Boolean.toString(deleted))).thenReturn(Flux.empty());
        StepVerifier.create(controller.getMessages(null, id, deleted ? "true" : "false")
                .contextWrite(authenticatedAs(actor))).verifyComplete();
        org.mockito.Mockito.verify(useCase).listMessages(id, actor, Boolean.toString(deleted));
    }

    @Test
    void validationErrorsKeepLegacyJsonFieldNames() {
        var notifications = org.mockito.Mockito.mock(
                pe.edu.vallegrande.vgmsnotifications.domain.port.in.SendNotificationUseCase.class);
        var notificationController = new NotificationRest(notifications);
        var client = org.springframework.test.web.reactive.server.WebTestClient.bindToController(notificationController)
                .controllerAdvice(new pe.edu.vallegrande.vgmsnotifications.infrastructure.exception.GlobalExceptionHandler())
                .build();
        client.post().uri("/api/v1/notifications/deliveries")
                .contentType(org.springframework.http.MediaType.APPLICATION_JSON)
                .bodyValue("{\"canal\":\"web\",\"tipo\":\"general\",\"mensaje\":\"Aviso\"}")
                .exchange().expectStatus().isEqualTo(422)
                .expectBody().jsonPath("$.fieldErrors[0].field").isEqualTo("destinatarioId")
                .jsonPath("$.fieldErrors[0].message").isEqualTo("Este campo es obligatorio");
        org.mockito.Mockito.verifyNoInteractions(notifications);
    }

    @Test
    void invalidConversationInputIsRejectedBeforeTheUseCaseRuns() {
        var client = org.springframework.test.web.reactive.server.WebTestClient.bindToController(controller)
                .controllerAdvice(new pe.edu.vallegrande.vgmsnotifications.infrastructure.exception.GlobalExceptionHandler())
                .build();
        client.post().uri("/api/v1/notifications/conversations")
                .contentType(org.springframework.http.MediaType.APPLICATION_JSON)
                .bodyValue("{}")
                .exchange().expectStatus().isEqualTo(422)
                .expectBody().jsonPath("$.fieldErrors[*].field").value(
                        org.hamcrest.Matchers.containsInAnyOrder("title", "type", "createdBy", "participants"));
        org.mockito.Mockito.verifyNoInteractions(useCase);
    }

    @Test
    void blankConversationMessageIsRejectedBeforeTheUseCaseRuns() {
        var client = org.springframework.test.web.reactive.server.WebTestClient.bindToController(controller)
                .controllerAdvice(new pe.edu.vallegrande.vgmsnotifications.infrastructure.exception.GlobalExceptionHandler())
                .build();
        client.post().uri("/api/v1/notifications/conversations/" + UUID.randomUUID() + "/messages")
                .contentType(org.springframework.http.MediaType.APPLICATION_JSON)
                .bodyValue("{\"senderUserId\":\"" + UUID.randomUUID() + "\",\"body\":\"  \"}")
                .exchange().expectStatus().isEqualTo(422)
                .expectBody().jsonPath("$.fieldErrors[0].field").isEqualTo("body");
        org.mockito.Mockito.verifyNoInteractions(useCase);
    }

    @Test
    void creationDelegatesParticipantsAndKeepsTheJsonContract() {
        UUID creator = UUID.randomUUID();
        UUID contact = UUID.randomUUID();
        UUID id = UUID.randomUUID();
        Conversation conversation = pe.edu.vallegrande.vgmsnotifications.support.DomainFixtures.conversation();
        conversation.setId(id);
        conversation.setTitle("Prueba");
        conversation.setType("direct");
        conversation.setCreatedBy(creator);
        conversation.setParticipants(List.of(creator, contact));
        conversation.setMessageCount(0);
        when(useCase.createConversation(any(), any(), any(), any(), org.mockito.ArgumentMatchers.isNull())).thenReturn(Mono.just(conversation));

        ConversationCreateRequest request = new ConversationCreateRequest();
        request.setTitle("Prueba");
        request.setType("direct");
        request.setCreatedBy(creator);
        request.setParticipants(List.of(creator, contact, creator));

        StepVerifier.create(controller.create(null, null, request).contextWrite(authenticatedAs(creator)))
                .assertNext(response -> {
                    assertThat(response.getId()).isEqualTo(id);
                    assertThat(response.getTitle()).isEqualTo("Prueba");
                    assertThat(response.getType()).isEqualTo("direct");
                    assertThat(response.getParticipants()).containsExactly(creator, contact);
                    assertThat(response.getMessageCount()).isZero();
                })
                .verifyComplete();

        ArgumentCaptor<UUID[]> captor = ArgumentCaptor.forClass(UUID[].class);
        verifyCreate(captor);
        assertThat(List.of(captor.getValue())).containsExactly(creator, contact, creator);
    }

    @Test
    void messageRequestDefaultsAndMapping() {
        UUID id = UUID.randomUUID();
        UUID sender = UUID.randomUUID();
        ConversationMessage message = ConversationMessage.restore(java.util.UUID.randomUUID(), java.util.UUID.randomUUID(), sender, false, null);
        message.setId(id);
        message.setSenderName("Docente");
        message.setBody("Hola");
        when(useCase.sendMessage(any(), any(), any())).thenReturn(Mono.just(message));

        ConversationMessageRequest request = new ConversationMessageRequest();
        request.setSenderUserId(sender);
        request.setBody("Hola");

        StepVerifier.create(controller.sendMessage(null, id, request).contextWrite(authenticatedAs(sender)))
                .assertNext(response -> {
                    assertThat(response.getId()).isEqualTo(id);
                    assertThat(response.getSenderUserId()).isEqualTo(sender);
                    assertThat(response.getBody()).isEqualTo("Hola");
                    assertThat(response.getIsRead()).isFalse();
                })
                .verifyComplete();
    }

    @Test
    void messageListingIsDelegatedToTheUseCase() {
        UUID id = UUID.randomUUID();
        UUID actor = UUID.randomUUID();
        when(useCase.listMessages(id, actor, "false")).thenReturn(Flux.empty());
        StepVerifier.create(controller.getMessages(null, id, "false").contextWrite(authenticatedAs(actor)))
                .verifyComplete();
        org.mockito.Mockito.verify(useCase).listMessages(id, actor, "false");
    }

    private reactor.util.context.Context authenticatedAs(UUID id) {
        return org.springframework.security.core.context.ReactiveSecurityContextHolder.withAuthentication(
                org.springframework.security.authentication.UsernamePasswordAuthenticationToken
                        .authenticated(id.toString(), null, List.of()));
    }

    @Test
    void requestedIdentityCannotOverrideThePrincipal() {
        UUID actor = UUID.randomUUID();
        UUID otherUser = UUID.randomUUID();
        StepVerifier.create(controller.list(null, otherUser, "false", null, null).contextWrite(authenticatedAs(actor)))
                .expectError(pe.edu.vallegrande.vgmsnotifications.domain.exception.BusinessException.class)
                .verify();
        org.mockito.Mockito.verifyNoInteractions(useCase);
    }

    private void verifyCreate(ArgumentCaptor<UUID[]> captor) {
        org.mockito.Mockito.verify(useCase).createConversation(eq("Prueba"), eq("direct"), any(UUID.class),
                captor.capture(), org.mockito.ArgumentMatchers.isNull());
    }

    @ParameterizedTest
    @ValueSource(strings = {"{}", "{\"pinned\":null}", "{\"pinned\":\"invalid\"}"})
    void invalidPinValueIsRejectedBeforeTheUseCase(String body) {
        var client = org.springframework.test.web.reactive.server.WebTestClient.bindToController(controller)
                .controllerAdvice(new pe.edu.vallegrande.vgmsnotifications.infrastructure.exception.GlobalExceptionHandler())
                .build();
        client.put().uri("/api/v1/notifications/conversations/" + UUID.randomUUID() + "/pin")
                .contentType(org.springframework.http.MediaType.APPLICATION_JSON).bodyValue(body)
                .exchange().expectStatus().isEqualTo(body.contains("invalid") ? 400 : 422);
        org.mockito.Mockito.verifyNoInteractions(useCase);
    }

    @Test
    void pinRequiresABody() {
        var client = org.springframework.test.web.reactive.server.WebTestClient.bindToController(controller)
                .controllerAdvice(new pe.edu.vallegrande.vgmsnotifications.infrastructure.exception.GlobalExceptionHandler())
                .build();
        client.put().uri("/api/v1/notifications/conversations/" + UUID.randomUUID() + "/pin")
                .exchange().expectStatus().isBadRequest();
        org.mockito.Mockito.verifyNoInteractions(useCase);
    }

    @ParameterizedTest
    @ValueSource(booleans = {true, false})
    void validPinValuesReachTheUseCase(boolean pinned) {
        UUID id = UUID.randomUUID();
        when(useCase.pinConversation(id, pinned, PIN_ACTOR)).thenReturn(Mono.empty());
        var client = org.springframework.test.web.reactive.server.WebTestClient.bindToController(controller)
                .webFilter((exchange, chain) -> chain.filter(exchange).contextWrite(authenticatedAs(PIN_ACTOR))).build();
        client.put().uri("/api/v1/notifications/conversations/" + id + "/pin")
                .contentType(org.springframework.http.MediaType.APPLICATION_JSON)
                .bodyValue(java.util.Map.of("pinned", pinned))
                .exchange().expectStatus().isOk();
        org.mockito.Mockito.verify(useCase).pinConversation(id, pinned, PIN_ACTOR);
    }
}
