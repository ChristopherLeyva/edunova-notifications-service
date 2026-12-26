package pe.edu.vallegrande.vgmsnotifications.infrastructure.adapter.in.rest.controller;

import java.util.UUID;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.NullSource;
import org.junit.jupiter.params.provider.ValueSource;
import static org.mockito.Mockito.*;
import pe.edu.vallegrande.vgmsnotifications.domain.port.in.ManageConversationsUseCase;
import pe.edu.vallegrande.vgmsnotifications.infrastructure.adapter.in.rest.mapper.ConversationRestMapper;
import org.springframework.web.server.ResponseStatusException;
import reactor.test.StepVerifier;

class ConversationFormatValidationTest {
    @ParameterizedTest
    @NullSource
    @ValueSource(strings = {"", "TRUE", "yes", "false OR true", "1"})
    void malformedDeletedIsRejectedBeforeIdentityAndUseCase(String value) {
        var useCase = mock(ManageConversationsUseCase.class);
        var controller = new ConversationRest(useCase, new ConversationRestMapper());
        StepVerifier.create(controller.getMessages(null, UUID.randomUUID(), value))
                .expectErrorMatches(error -> error instanceof ResponseStatusException status
                        && status.getStatusCode().value() == 422).verify();
        StepVerifier.create(controller.list(null, UUID.randomUUID(), value, null, null))
                .expectErrorMatches(error -> error instanceof ResponseStatusException status
                        && status.getStatusCode().value() == 422).verify();
        verifyNoInteractions(useCase);
    }
}
