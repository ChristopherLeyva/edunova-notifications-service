package pe.edu.vallegrande.vgmsnotifications.infrastructure.adapter.in.rest.controller;

import static org.mockito.Mockito.*;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.test.web.reactive.server.WebTestClient;
import pe.edu.vallegrande.vgmsnotifications.domain.model.result.ConversationContextResult;
import pe.edu.vallegrande.vgmsnotifications.domain.port.in.GetConversationContextUseCase;
import pe.edu.vallegrande.vgmsnotifications.domain.vo.*;
import pe.edu.vallegrande.vgmsnotifications.infrastructure.adapter.in.rest.mapper.ConversationContextRestMapper;
import pe.edu.vallegrande.vgmsnotifications.infrastructure.exception.GlobalExceptionHandler;
import reactor.core.publisher.Mono;

class ConversationContextRestTest {
    private final UUID school = UUID.randomUUID(), conversation = UUID.randomUUID();
    private final GetConversationContextUseCase useCase = mock(GetConversationContextUseCase.class);
    private final WebTestClient client = WebTestClient.bindToController(new ConversationContextRest(useCase,
            new ConversationContextRestMapper())).controllerAdvice(new GlobalExceptionHandler()).build();
    private final InstitutionProfile institution = new InstitutionProfile(school, "CN", "Colegio Norte",
            "https://images.example.test/logo.png", "Dirección registrada", "Perú", "Lima", "Cañete", "San Vicente", true);

    private ConversationContextResult context(UUID id) {
        var placement = new StudentAcademicContext("AVAILABLE", 1, "2026", 2, "Tercero", 3, "A");
        var children = List.of(new ConversationChild(UUID.randomUUID(), "José Pérez", "MALE", "MOTHER", true, placement),
                new ConversationChild(UUID.randomUUID(), "Otra estudiante", null, "MOTHER", false));
        return new ConversationContextResult(id, institution, List.of(new ConversationParticipant(UUID.randomUUID(),
                "Ana", "Pérez", "Ana Pérez", "PARENT", null, true, children)));
    }

    @Test
    void contextSerializesVerifiedInstitutionAndAcademicFamilyContract() {
        when(useCase.getContext(conversation)).thenReturn(Mono.just(context(conversation)));
        client.get().uri("/api/v1/notifications/conversations/" + conversation + "/context").exchange()
                .expectStatus().isOk().expectBody().jsonPath("$.institution.id").isEqualTo(school.toString())
                .jsonPath("$.institution.province").isEqualTo("Cañete")
                .jsonPath("$.participants[0].children[0].academic.gradeName").isEqualTo("Tercero")
                .jsonPath("$.participants[0].children[0].primary").isEqualTo(true)
                .jsonPath("$.participants[0].children[1].academic").isEmpty();
    }

    @Test
    void directoryDelegatesSearchAndPreservesNullConversationId() {
        when(useCase.getDirectory("jose", 5)).thenReturn(Mono.just(context(null)));
        client.get().uri("/api/v1/notifications/conversations/participants?q=jose&limit=5").exchange()
                .expectStatus().isOk().expectBody().jsonPath("$.conversationId").isEmpty()
                .jsonPath("$.participants[0].fullName").isEqualTo("Ana Pérez");
        verify(useCase).getDirectory("jose", 5);
    }

    @Test
    void institutionEndpointPreservesTheScopedIdentity() {
        when(useCase.getCurrentInstitution()).thenReturn(Mono.just(institution));
        client.get().uri("/api/v1/notifications/conversations/institution").exchange().expectStatus().isOk()
                .expectBody().jsonPath("$.id").isEqualTo(school.toString()).jsonPath("$.name").isEqualTo("Colegio Norte");
    }

    @ParameterizedTest
    @ValueSource(strings = {"limit=0", "limit=-1", "limit=51", "limit=invalid"})
    void invalidDirectoryLimitIsRejectedByWebFluxBeforeTheUseCase(String query) {
        client.get().uri("/api/v1/notifications/conversations/participants?" + query).exchange()
                .expectStatus().isEqualTo(query.contains("invalid") ? 400 : 422);
        verifyNoInteractions(useCase);
    }

    @Test
    void oversizedDirectorySearchIsRejectedByNativeHandlerValidation() {
        client.get().uri(builder -> builder.path("/api/v1/notifications/conversations/participants")
                        .queryParam("q", "a".repeat(101)).build()).exchange()
                .expectStatus().isEqualTo(422).expectBody()
                .jsonPath("$.fieldErrors[0].field").isEqualTo("q");
        verifyNoInteractions(useCase);
    }

    @Test
    void directoryAcceptsTheMaximumSearchLengthAndLimit() {
        String query = "a".repeat(100);
        when(useCase.getDirectory(query, 50)).thenReturn(Mono.just(context(null)));
        client.get().uri(builder -> builder.path("/api/v1/notifications/conversations/participants")
                .queryParam("q", query).queryParam("limit", 50).build()).exchange().expectStatus().isOk();
        verify(useCase).getDirectory(query, 50);
    }
    @Test
    void controlCharactersInSearchAreRejectedBeforeTheUseCase() {
        client.get().uri(builder -> builder.path("/api/v1/notifications/conversations/participants")
                .queryParam("q", "name\nother").build()).exchange().expectStatus().isEqualTo(422);
        verifyNoInteractions(useCase);
    }

}
