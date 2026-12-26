package pe.edu.vallegrande.vgmsnotifications.application.usecase;

import pe.edu.vallegrande.vgmsnotifications.domain.vo.FailureReason;
import pe.edu.vallegrande.vgmsnotifications.domain.exception.BusinessException;
import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import pe.edu.vallegrande.vgmsnotifications.domain.model.Conversation;
import pe.edu.vallegrande.vgmsnotifications.domain.model.ConversationMessage;
import pe.edu.vallegrande.vgmsnotifications.domain.vo.UserProfile;
import pe.edu.vallegrande.vgmsnotifications.domain.port.out.ConversationMessageRepositoryPort;
import pe.edu.vallegrande.vgmsnotifications.domain.port.out.ConversationRepositoryPort;
import pe.edu.vallegrande.vgmsnotifications.domain.port.out.CallerClientPort;
import pe.edu.vallegrande.vgmsnotifications.domain.port.out.UserClientPort;
import pe.edu.vallegrande.vgmsnotifications.domain.exception.UnauthenticatedException;
import pe.edu.vallegrande.vgmsnotifications.domain.model.BusinessErrors;
import reactor.core.publisher.Flux;
import reactor.core.publisher.Mono;
import reactor.test.StepVerifier;

class ManageConversationsPrivacyTest {

    private final ConversationRepositoryPort conversations = mock(ConversationRepositoryPort.class);
    private final ConversationMessageRepositoryPort messages = mock(ConversationMessageRepositoryPort.class);
    private final UserClientPort users = mock(UserClientPort.class);
    private final CallerClientPort identityProvider = mock(CallerClientPort.class);
    private final pe.edu.vallegrande.vgmsnotifications.domain.port.out.InstitutionClientPort institutions =
            mock(pe.edu.vallegrande.vgmsnotifications.domain.port.out.InstitutionClientPort.class);

    private ConversationService useCase() {
        when(institutions.getInstitution(any())).thenAnswer(call -> Mono.just(
                new pe.edu.vallegrande.vgmsnotifications.domain.vo.InstitutionProfile(call.getArgument(0),
                        "TEST", "Institución de prueba", null, null, null, null, null, null, true)));
        return new ConversationService(conversations, messages, users, identityProvider,
                new BusinessErrors(), () -> identityProvider.resolveWithTenant()
                        .map(actor -> java.util.Optional.ofNullable(actor.tenantId()).map(UUID::fromString)), institutions);
    }

    @Test
    void participantsFromAnotherSchoolAreRejected() {
        UUID creator = UUID.randomUUID();
        UUID contact = UUID.randomUUID();
        UUID tenant = UUID.randomUUID();
        when(identityProvider.resolveWithTenant()).thenReturn(Mono.just(
                new CallerClientPort.Caller(creator, "DIRECTOR", tenant.toString())));
        when(users.getUserForAuthorization(contact)).thenReturn(Mono.just(
                new UserProfile(contact, null, null, UUID.randomUUID().toString(), true)));

        StepVerifier.create(useCase().createConversation("Prueba", "direct", creator, new UUID[]{contact}))
                .expectErrorMatches(error -> error instanceof BusinessException business
                        && business.reason() == FailureReason.ACCESS_DENIED)
                .verify();
        verify(conversations, never()).save(any());
    }

    @Test
    void participantsOfTheSameSchoolAreAccepted() {
        UUID creator = UUID.randomUUID();
        UUID contact = UUID.randomUUID();
        UUID tenant = UUID.randomUUID();
        when(identityProvider.resolveWithTenant()).thenReturn(Mono.just(
                new CallerClientPort.Caller(creator, "DIRECTOR", tenant.toString())));
        when(users.getUserForAuthorization(contact)).thenReturn(Mono.just(
                new UserProfile(contact, null, null, tenant.toString(), true)));
        when(conversations.createIfAbsent(any(), any())).thenAnswer(inv -> {
            Conversation value = inv.getArgument(1); value.setId(inv.getArgument(0)); return Mono.just(value);
        });

        StepVerifier.create(useCase().createConversation("Prueba", "direct", creator,
                        new UUID[]{creator, contact, creator}))
                .assertNext(saved -> assertThat(saved.getParticipants()).containsExactly(creator, contact))
                .verifyComplete();
        verify(conversations).createIfAbsent(any(), any(Conversation.class));
    }

    @Test
    void creatorWithoutSchoolCannotCreateConversations() {
        UUID creator = UUID.randomUUID();
        when(identityProvider.resolveWithTenant()).thenReturn(Mono.just(
                new CallerClientPort.Caller(creator, "DIRECTOR", null)));
        StepVerifier.create(useCase().createConversation("Prueba", "direct", creator, new UUID[]{creator}))
                .expectErrorMatches(error -> error instanceof BusinessException business
                        && business.reason() == FailureReason.ACCESS_DENIED)
                .verify();
    }

    @Test
    void knowingConversationIdDoesNotAllowReadingOrWritingItsMessages() {
        UUID id = UUID.randomUUID();
        UUID outsider = UUID.randomUUID();
        UUID tenant = UUID.randomUUID();
        Conversation conversation = pe.edu.vallegrande.vgmsnotifications.support.DomainFixtures.conversation();
        conversation.setTenantId(tenant);
        conversation.setParticipants(List.of(UUID.randomUUID()));
        when(identityProvider.requireAuthenticated()).thenReturn(Mono.just(
                new CallerClientPort.Caller(outsider, "PARENT", tenant.toString())));
        when(conversations.findById(id)).thenReturn(Mono.just(conversation));
        when(conversations.findByIdForUpdate(id)).thenReturn(Mono.just(conversation));
        when(messages.findByConversationId(id)).thenReturn(Flux.empty());
        when(messages.save(any(ConversationMessage.class)))
                .thenAnswer(inv -> Mono.just(inv.getArgument(0)));

        StepVerifier.create(useCase().listMessages(id, outsider, false))
                .expectErrorMatches(error -> error instanceof pe.edu.vallegrande.vgmsnotifications.domain.exception.NotificationNotFoundException)
                .verify();
        StepVerifier.create(useCase().sendMessage(id, outsider, "Prueba"))
                .expectErrorMatches(error -> error instanceof pe.edu.vallegrande.vgmsnotifications.domain.exception.NotificationNotFoundException)
                .verify();
        verify(messages, never()).findByConversationId(any());
        verify(messages, never()).save(any());
    }

    @Test
    void aSenderLookupFailureIsPropagatedInsteadOfSendingAsAnonymous() {
        UUID actor = UUID.randomUUID();
        UUID tenant = UUID.randomUUID();
        UUID id = UUID.randomUUID();
        Conversation conversation = Conversation.create("Chat", "direct", actor, List.of(actor, UUID.randomUUID()), tenant,
                java.time.LocalDateTime.now());
        conversation.setId(id);
        var caller = new CallerClientPort.Caller(actor, "PARENT", tenant.toString());
        when(identityProvider.requireAuthenticated()).thenReturn(Mono.just(caller));
        when(identityProvider.resolveWithTenant()).thenReturn(Mono.just(caller));
        when(conversations.findById(id)).thenReturn(Mono.just(conversation));
        when(conversations.findByIdForUpdate(id)).thenReturn(Mono.just(conversation));
        when(users.getUserForAuthorization(actor)).thenReturn(Mono.error(
                new pe.edu.vallegrande.vgmsnotifications.domain.exception.DependencyUnavailableException("usuarios caído")));

        StepVerifier.create(useCase().sendMessage(id, actor, "Hola"))
                .expectError(pe.edu.vallegrande.vgmsnotifications.domain.exception.DependencyUnavailableException.class)
                .verify();
        verify(messages, never()).save(any());
    }

    @Test
    void selectsConversationListingsWithinTheAuthenticatedTenant() {
        UUID actor = UUID.randomUUID();
        UUID tenant = UUID.randomUUID();
        var caller = new CallerClientPort.Caller(actor, "DIRECTOR", tenant.toString());
        when(identityProvider.requireAuthenticated()).thenReturn(Mono.just(caller));
        when(identityProvider.resolveWithTenant()).thenReturn(Mono.just(caller));
        when(conversations.findByTenantIdAndParticipant(tenant, actor)).thenReturn(Flux.empty());
        when(conversations.findDeletedByTenantIdAndParticipant(tenant, actor)).thenReturn(Flux.empty());

        var service = useCase();
        StepVerifier.create(service.listConversations(actor, "false")).verifyComplete();
        verify(conversations).findByTenantIdAndParticipant(tenant, actor);
        verify(conversations, never()).findDeletedByTenantIdAndParticipant(tenant, actor);

        StepVerifier.create(service.listConversations(actor, "true")).verifyComplete();
        verify(conversations).findDeletedByTenantIdAndParticipant(tenant, actor);
        verify(conversations).findByTenantIdAndParticipant(tenant, actor);
    }

    @org.junit.jupiter.params.ParameterizedTest
    @org.junit.jupiter.params.provider.ValueSource(strings = {"yes", "1", "TRUE", "", "false OR true"})
    void invalidLifecycleSelectionsNeverReachRepositories(String selection) {
        var service = useCase();
        StepVerifier.create(service.listConversations(UUID.randomUUID(), selection))
                .expectError(BusinessException.class).verify();
        StepVerifier.create(service.listMessages(UUID.randomUUID(), UUID.randomUUID(), selection))
                .expectError(BusinessException.class).verify();
        org.mockito.Mockito.verifyNoInteractions(conversations);
    }

    @Test
    void cannotImpersonateAnotherUserInbox() {
        UUID actor = UUID.randomUUID();
        UUID other = UUID.randomUUID();
        when(identityProvider.requireAuthenticated()).thenReturn(Mono.just(
                new CallerClientPort.Caller(actor, "PARENT", null)));
        when(conversations.findByParticipant(any())).thenReturn(Flux.empty());

        StepVerifier.create(useCase().listConversations(other, false))
                .expectErrorMatches(error -> error instanceof BusinessException business
                        && business.reason() == FailureReason.ACCESS_DENIED)
                .verify();
        verify(conversations, never()).findByParticipant(any());
    }

    @Test
    void unauthenticatedCallerIsRejected() {
        UUID id = UUID.randomUUID();
        when(identityProvider.requireAuthenticated())
                .thenReturn(Mono.error(new UnauthenticatedException("Se requiere un usuario autenticado")));
        StepVerifier.create(useCase().getConversation(id, UUID.randomUUID()))
                .expectError(UnauthenticatedException.class)
                .verify();
        assertThat(id).isNotNull();
    }
}
