package pe.edu.vallegrande.vgmsnotifications.application.usecase;

import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import pe.edu.vallegrande.vgmsnotifications.domain.exception.NotificationNotFoundException;
import pe.edu.vallegrande.vgmsnotifications.domain.model.BusinessErrors;
import pe.edu.vallegrande.vgmsnotifications.domain.model.Conversation;
import pe.edu.vallegrande.vgmsnotifications.domain.port.out.*;
import reactor.core.publisher.Mono;
import reactor.test.StepVerifier;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

class TwoInstitutionConversationSecurityTest {
    @Test
    void bothInstitutionsRejectCrossReadsAndMutationsWithoutChangingTheOtherResource() {
        UUID schoolA = UUID.randomUUID(), schoolB = UUID.randomUUID();
        UUID parentA = UUID.randomUUID(), parentB = UUID.randomUUID();
        var conversationA = conversation(schoolA, parentA);
        var conversationB = conversation(schoolB, parentB);
        var conversations = mock(ConversationRepositoryPort.class);
        var messages = mock(ConversationMessageRepositoryPort.class);
        when(conversations.findById(conversationA.getId())).thenReturn(Mono.just(conversationA));
        when(conversations.findByIdForUpdate(conversationA.getId())).thenReturn(Mono.just(conversationA));
        when(conversations.findById(conversationB.getId())).thenReturn(Mono.just(conversationB));
        when(conversations.findByIdForUpdate(conversationB.getId())).thenReturn(Mono.just(conversationB));

        var serviceA = service(schoolA, parentA, conversations, messages);
        var serviceB = service(schoolB, parentB, conversations, messages);
        StepVerifier.create(serviceA.getConversation(conversationA.getId(), parentA)).expectNext(conversationA).verifyComplete();
        StepVerifier.create(serviceB.getConversation(conversationB.getId(), parentB)).expectNext(conversationB).verifyComplete();
        StepVerifier.create(serviceA.getConversation(conversationB.getId(), parentA))
                .expectError(NotificationNotFoundException.class).verify();
        StepVerifier.create(serviceB.getConversation(conversationA.getId(), parentB))
                .expectError(NotificationNotFoundException.class).verify();
        StepVerifier.create(serviceA.pinConversation(conversationB.getId(), true, parentA))
                .expectError(NotificationNotFoundException.class).verify();
        StepVerifier.create(serviceB.deleteConversation(conversationA.getId(), parentB))
                .expectError(NotificationNotFoundException.class).verify();

        UUID foreignMessage = UUID.randomUUID();
        for (var operation : List.<org.reactivestreams.Publisher<?>>of(
                serviceA.listMessages(conversationB.getId(), parentA, false),
                serviceA.listMessages(conversationB.getId(), parentA, true),
                serviceA.updateConversation(conversationB.getId(), "Changed title", parentA),
                serviceA.restoreConversation(conversationB.getId(), parentA),
                serviceA.editMessage(conversationB.getId(), foreignMessage, "Changed message"),
                serviceA.deleteMessage(conversationB.getId(), foreignMessage, parentA),
                serviceA.restoreMessage(conversationB.getId(), foreignMessage, parentA),
                serviceB.listMessages(conversationA.getId(), parentB, false),
                serviceB.restoreConversation(conversationA.getId(), parentB))) {
            StepVerifier.create(reactor.core.publisher.Flux.from(operation))
                    .expectError(NotificationNotFoundException.class).verify();
        }

        assertThat(conversationA.getTitle()).isEqualTo("Private institution conversation");
        assertThat(conversationB.getTitle()).isEqualTo("Private institution conversation");
        assertThat(conversationA.getIsActive()).isTrue();
        assertThat(conversationB.getIsActive()).isTrue();
        assertThat(conversationA.getIsPinned()).isFalse();
        assertThat(conversationB.getIsPinned()).isFalse();
        assertThat(conversationA.getDeletedAt()).isNull();
        assertThat(conversationB.getDeletedAt()).isNull();
        verify(conversations, never()).save(any());
        verify(conversations, never()).setDeleted(any(), any(), anyBoolean());
        verifyNoInteractions(messages);
    }

    private Conversation conversation(UUID school, UUID parent) {
        var conversation = pe.edu.vallegrande.vgmsnotifications.support.DomainFixtures.conversation();
        conversation.setId(UUID.randomUUID());
        conversation.setTenantId(school);
        conversation.setCreatedBy(parent);
        conversation.setTitle("Private institution conversation");
        conversation.setParticipants(List.of(parent));
        conversation.setIsActive(true);
        conversation.setIsPinned(false);
        return conversation;
    }

    private ConversationService service(UUID school, UUID user, ConversationRepositoryPort conversations,
                                         ConversationMessageRepositoryPort messages) {
        var caller = mock(CallerClientPort.class);
        when(caller.requireAuthenticated()).thenReturn(Mono.just(new CallerClientPort.Caller(user, "DIRECTOR", school.toString())));
        return new ConversationService(conversations, messages, mock(UserClientPort.class), caller,
                new BusinessErrors(), () -> Mono.just(Optional.of(school)), mock(InstitutionClientPort.class));
    }
}
