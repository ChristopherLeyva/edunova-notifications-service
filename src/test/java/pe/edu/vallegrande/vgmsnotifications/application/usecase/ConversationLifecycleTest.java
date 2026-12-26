package pe.edu.vallegrande.vgmsnotifications.application.usecase;

import pe.edu.vallegrande.vgmsnotifications.domain.vo.FailureReason;
import pe.edu.vallegrande.vgmsnotifications.domain.exception.BusinessException;
import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

import java.time.LocalDateTime;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import pe.edu.vallegrande.vgmsnotifications.domain.model.BusinessErrors;
import pe.edu.vallegrande.vgmsnotifications.domain.model.Conversation;
import pe.edu.vallegrande.vgmsnotifications.domain.model.ConversationMessage;
import pe.edu.vallegrande.vgmsnotifications.domain.port.out.*;
import reactor.core.publisher.Mono;
import reactor.test.StepVerifier;

/** Prepared lifecycle regressions; execution is deferred until authorized. */
class ConversationLifecycleTest {
    private final UUID school = UUID.randomUUID(), creator = UUID.randomUUID(), parent = UUID.randomUUID();
    private final ConversationRepositoryPort conversations = mock(ConversationRepositoryPort.class);
    private final ConversationMessageRepositoryPort messages = mock(ConversationMessageRepositoryPort.class);
    private final CallerClientPort caller = mock(CallerClientPort.class);

    private Conversation conversation() {
        var value = pe.edu.vallegrande.vgmsnotifications.support.DomainFixtures.conversation();
        value.setId(UUID.randomUUID());
        value.setCreatedBy(creator);
        value.setTenantId(school);
        value.setParticipants(List.of(creator, parent));
        value.setIsActive(true);
        when(conversations.findById(value.getId())).thenReturn(Mono.just(value));
        when(conversations.findByIdForUpdate(value.getId())).thenReturn(Mono.just(value));
        return value;
    }

    private ConversationService service(UUID user, String role, UUID tenant) {
        when(caller.requireAuthenticated()).thenReturn(Mono.just(new CallerClientPort.Caller(user, role, tenant.toString())));
        return new ConversationService(conversations, messages, mock(UserClientPort.class), caller,
                new BusinessErrors(), () -> Mono.just(java.util.Optional.of(tenant)), mock(InstitutionClientPort.class));
    }

    @Test
    void membershipAloneDoesNotAllowDeletingTheWholeConversation() {
        var conversation = conversation();
        StepVerifier.create(service(parent, "PARENT", school).deleteConversation(conversation.getId(), parent))
                .expectErrorMatches(error -> error instanceof BusinessException business
                        && business.reason() == FailureReason.ACCESS_DENIED).verify();
        verify(conversations, never()).setDeleted(any(), any(), anyBoolean());
    }

    @Test
    void ownerCanMoveConversationToTrashAndRestoreWithoutRemovingMessages() {
        var conversation = conversation();
        when(conversations.setDeleted(conversation.getId(), creator, true)).thenAnswer(ignored -> {
            conversation.setIsActive(false);
            conversation.setDeletedAt(LocalDateTime.now(java.time.ZoneId.of("America/Lima")));
            return Mono.just(conversation);
        });
        when(conversations.setDeleted(conversation.getId(), creator, false)).thenAnswer(ignored -> {
            conversation.setIsActive(true);
            conversation.setDeletedAt(null);
            return Mono.just(conversation);
        });
        var service = service(creator, "DIRECTOR", school);
        StepVerifier.create(service.deleteConversation(conversation.getId(), creator)).verifyComplete();
        assertThat(conversation.getDeletedAt()).isNotNull();
        StepVerifier.create(service.restoreConversation(conversation.getId(), creator))
                .assertNext(restored -> {
                    assertThat(restored.getIsActive()).isTrue();
                    assertThat(restored.getDeletedAt()).isNull();
                }).verifyComplete();
        verifyNoInteractions(messages);
    }

    @Test
    void managerCannotRewriteAnotherParticipantsMessage() {
        var conversation = conversation();
        var message = message(conversation);
        StepVerifier.create(service(creator, "ADMIN", school)
                        .editMessage(conversation.getId(), message.getId(), "Changed attribution"))
                .expectErrorMatches(error -> error instanceof BusinessException business
                        && business.reason() == FailureReason.ACCESS_DENIED).verify();
        verify(messages, never()).save(any());
    }

    @Test
    void authorCanDeleteAndRestoreOwnMessageWithSummaryRefresh() {
        var conversation = conversation();
        var message = message(conversation);
        when(conversations.refreshMessageSummary(conversation.getId(), parent)).thenReturn(Mono.empty());
        when(messages.setDeleted(conversation.getId(), message.getId(), parent, true)).thenAnswer(ignored -> {
            message.setDeletedAt(LocalDateTime.now(java.time.ZoneId.of("America/Lima")));
            return Mono.just(message);
        });
        when(messages.setDeleted(conversation.getId(), message.getId(), parent, false)).thenAnswer(ignored -> {
            message.setDeletedAt(null);
            return Mono.just(message);
        });
        var service = service(parent, "PARENT", school);
        StepVerifier.create(service.deleteMessage(conversation.getId(), message.getId(), parent)).verifyComplete();
        StepVerifier.create(service.restoreMessage(conversation.getId(), message.getId(), parent))
                .assertNext(restored -> {
                    assertThat(restored.getDeletedAt()).isNull();
                    assertThat(restored.getBody()).isEqualTo("Original message");
                }).verifyComplete();
        verify(conversations, times(2)).refreshMessageSummary(conversation.getId(), parent);
    }

    @Test
    void administratorFromAnotherTenantCannotRestoreAConversation() {
        var conversation = conversation();
        conversation.setIsActive(false);
        conversation.setDeletedAt(LocalDateTime.now(java.time.ZoneId.of("America/Lima")));
        StepVerifier.create(service(creator, "ADMIN", UUID.randomUUID()).restoreConversation(conversation.getId(), creator))
                .expectErrorMatches(error -> error instanceof pe.edu.vallegrande.vgmsnotifications.domain.exception.NotificationNotFoundException).verify();
        verify(conversations, never()).setDeleted(any(), any(), anyBoolean());
    }

    private ConversationMessage message(Conversation conversation) {
        var value = ConversationMessage.restore(java.util.UUID.randomUUID(), conversation.getId(), parent, false, null);
        value.setId(UUID.randomUUID());
        value.setTenantId(school);
        value.setBody("Original message");
        when(messages.findById(conversation.getId(), value.getId())).thenReturn(Mono.just(value));
        return value;
    }
}
