package pe.edu.vallegrande.vgmsnotifications.application.usecase;

import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.reactivestreams.Publisher;
import pe.edu.vallegrande.vgmsnotifications.domain.model.BusinessErrors;
import pe.edu.vallegrande.vgmsnotifications.domain.port.out.*;
import reactor.core.publisher.Flux;
import reactor.core.publisher.Mono;
import reactor.test.StepVerifier;
import static org.mockito.Mockito.*;

class ConversationMissingIdentityTest {
    @Test void explicitActorCannotOverrideTheAuthenticatedCaller() {
        var callers = mock(CallerClientPort.class);
        var conversations = mock(ConversationRepositoryPort.class);
        var messages = mock(ConversationMessageRepositoryPort.class);
        var service = new ConversationService(conversations, messages, mock(UserClientPort.class), callers,
                new BusinessErrors(), mock(TenantScopeClientPort.class), mock(InstitutionClientPort.class));
        UUID actor = UUID.randomUUID(), other = UUID.randomUUID(), id = UUID.randomUUID();
        when(callers.requireAuthenticated()).thenReturn(Mono.just(new CallerClientPort.Caller(actor, "ADMIN", UUID.randomUUID().toString())));
        for (Publisher<?> operation : List.<Publisher<?>>of(service.getConversation(id, other),
                service.pinConversation(id, true, other), service.deleteConversation(id, other))) {
            StepVerifier.create(Flux.from(operation)).expectErrorMatches(error ->
                    error instanceof pe.edu.vallegrande.vgmsnotifications.domain.exception.BusinessException failure
                            && failure.reason() == pe.edu.vallegrande.vgmsnotifications.domain.vo.FailureReason.ACCESS_DENIED).verify();
        }
        verifyNoInteractions(conversations, messages);
    }

    @Test void noConversationReadOrMutationRunsWithoutVerifiedIdentityAndTenant() {
        CallerClientPort callers = mock(CallerClientPort.class);
        ConversationRepositoryPort conversations = mock(ConversationRepositoryPort.class);
        ConversationMessageRepositoryPort messages = mock(ConversationMessageRepositoryPort.class);
        ConversationService service = new ConversationService(conversations, messages, mock(UserClientPort.class),
                callers, new BusinessErrors(), mock(TenantScopeClientPort.class), mock(InstitutionClientPort.class));
        UUID id = UUID.randomUUID();
        UUID messageId = UUID.randomUUID();
        for (Mono<CallerClientPort.Caller> identity : List.of(Mono.<CallerClientPort.Caller>empty(),
                Mono.just(new CallerClientPort.Caller(UUID.randomUUID(), "ADMIN", null)))) {
            when(callers.requireAuthenticated()).thenReturn(identity);
            List<Publisher<?>> operations = List.of(service.getConversation(id, UUID.randomUUID()), service.listMessages(id, UUID.randomUUID(), false), service.listMessages(id, UUID.randomUUID(), true),
                    service.pinConversation(id, true, UUID.randomUUID()), service.deleteConversation(id, UUID.randomUUID()),
                    service.updateConversation(id, "Reunión", UUID.randomUUID()), service.restoreConversation(id, UUID.randomUUID()),
                    service.editMessage(id, messageId, "Mensaje"), service.deleteMessage(id, messageId, UUID.randomUUID()),
                    service.restoreMessage(id, messageId, UUID.randomUUID()));
            for (Publisher<?> operation : operations) {
                StepVerifier.create(Flux.from(operation)).expectError().verify();
            }
        }
        verifyNoInteractions(conversations, messages);
    }
}
