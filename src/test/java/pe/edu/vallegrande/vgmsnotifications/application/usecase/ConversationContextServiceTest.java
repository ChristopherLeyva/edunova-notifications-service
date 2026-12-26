package pe.edu.vallegrande.vgmsnotifications.application.usecase;

import pe.edu.vallegrande.vgmsnotifications.domain.vo.FailureReason;
import pe.edu.vallegrande.vgmsnotifications.domain.exception.BusinessException;
import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.*;

import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.BeforeEach;
import pe.edu.vallegrande.vgmsnotifications.domain.model.BusinessErrors;
import pe.edu.vallegrande.vgmsnotifications.domain.model.Conversation;
import pe.edu.vallegrande.vgmsnotifications.domain.port.in.EnrichConversationAcademicContextUseCase;
import pe.edu.vallegrande.vgmsnotifications.domain.port.out.*;
import pe.edu.vallegrande.vgmsnotifications.domain.vo.*;
import reactor.core.publisher.Mono;
import reactor.test.StepVerifier;

/** Institution, family privacy and contextual identity regressions. */
class ConversationContextServiceTest {
    private final UUID school = UUID.randomUUID(), parent = UUID.randomUUID();
    private final UserClientPort users = mock(UserClientPort.class);
    private final InstitutionClientPort institutions = mock(InstitutionClientPort.class);
    private final ConversationRepositoryPort conversations = mock(ConversationRepositoryPort.class);
    private final CallerClientPort caller = mock(CallerClientPort.class);
    private final EnrichConversationAcademicContextUseCase academics = mock(EnrichConversationAcademicContextUseCase.class);
    private final ConversationContextService service = new ConversationContextService(users, institutions,
            conversations, caller, () -> Mono.just(Optional.of(school)), new BusinessErrors(), academics);

    @BeforeEach
    void preserveFamilyContext() {
        when(academics.enrich(any())).thenAnswer(call -> Mono.just(call.getArgument(0)));
    }

    private void authenticate(String role) {
        when(caller.requireAuthenticated()).thenReturn(Mono.just(
                new CallerClientPort.Caller(parent, role, school.toString())));
    }

    private void institution() {
        when(institutions.getInstitution(school)).thenReturn(Mono.just(new InstitutionProfile(
                school, "TEST", "Institución real", null, null, null, null, null, null, true)));
    }

    @Test
    void profileReturnsAllOwnActiveChildrenFromTheVerifiedInstitution() {
        authenticate("PARENT");
        institution();
        UUID first = UUID.randomUUID(), second = UUID.randomUUID(), foreign = UUID.randomUUID();
        when(users.getConversationContact(parent)).thenReturn(Mono.just(person(parent, "PARENT", school, true)));
        when(users.getConversationContact(first)).thenReturn(Mono.just(person(first, "STUDENT", school, true)));
        when(users.getConversationContact(second)).thenReturn(Mono.just(person(second, "STUDENT", school, true)));
        when(users.getConversationContact(foreign)).thenReturn(Mono.just(person(foreign, "STUDENT", UUID.randomUUID(), true)));
        when(users.getConversationChildren(parent)).thenReturn(Mono.just(List.of(
                new ConversationFamilyLink(parent, first, "MOTHER", true, FamilyLinkStatus.CREATED),
                new ConversationFamilyLink(parent, second, "MOTHER", false, FamilyLinkStatus.CREATED),
                new ConversationFamilyLink(parent, foreign, "MOTHER", false, FamilyLinkStatus.CREATED))));

        StepVerifier.create(service.getCurrentProfile()).assertNext(result -> {
            assertThat(result.institution().id()).isEqualTo(school);
            assertThat(result.participants()).hasSize(1);
            assertThat(result.participants().get(0).id()).isEqualTo(parent);
            assertThat(result.participants().get(0).children()).extracting(ConversationChild::id)
                    .containsExactly(first, second);
        }).verifyComplete();
        verifyNoInteractions(conversations);
    }

    @Test
    void parentCannotBrowseOtherFamilies() {
        authenticate("PARENT");
        StepVerifier.create(service.getDirectory(null, 50)).expectErrorMatches(error -> error instanceof BusinessException business
                        && business.reason() == FailureReason.ACCESS_DENIED).verify();
        verifyNoInteractions(users, institutions, conversations);
    }

    @Test
    void directorySearchUsesApprovedActiveChildrenFromTheSameInstitution() {
        authenticate("TEACHER");
        institution();
        UUID child = UUID.randomUUID(), pending = UUID.randomUUID(), foreign = UUID.randomUUID();
        when(users.getConversationDirectoryUsers()).thenReturn(Mono.just(List.of(
                new ConversationContact(parent, "María", "Pérez", "PARENT", null, school, true),
                new ConversationContact(child, "José", "Pérez", "STUDENT", "MALE", school, true),
                new ConversationContact(pending, "Pendiente", "Pérez", "STUDENT", null, school, true),
                new ConversationContact(foreign, "Otra", "Sede", "STUDENT", null, UUID.randomUUID(), true))));
        when(users.getConversationDirectoryLinks()).thenReturn(Mono.just(List.of(
                new ConversationFamilyLink(parent, child, "MOTHER", true, FamilyLinkStatus.CREATED),
                new ConversationFamilyLink(parent, pending, "MOTHER", false, FamilyLinkStatus.PENDING),
                new ConversationFamilyLink(parent, foreign, "MOTHER", false, FamilyLinkStatus.CREATED))));

        StepVerifier.create(service.getDirectory("jose", 50)).assertNext(result -> {
            assertThat(result.institution().id()).isEqualTo(school);
            assertThat(result.participants()).hasSize(1);
            var person = result.participants().get(0);
            assertThat(person.gender()).isNull();
            assertThat(person.children()).extracting(ConversationChild::id).containsExactly(child);
        }).verifyComplete();
    }

    @Test
    void membershipDoesNotAllowReadingContextFromAnotherInstitution() {
        authenticate("PARENT");
        var conversation = pe.edu.vallegrande.vgmsnotifications.support.DomainFixtures.conversation();
        conversation.setId(UUID.randomUUID());
        conversation.setTenantId(UUID.randomUUID());
        conversation.setParticipants(List.of(parent));
        when(conversations.findByTenantIdAndId(school, conversation.getId())).thenReturn(Mono.just(conversation));

        StepVerifier.create(service.getContext(conversation.getId())).expectErrorMatches(error -> error instanceof BusinessException business
                        && business.reason() == FailureReason.ACCESS_DENIED).verify();
        verifyNoInteractions(users, institutions);
    }

    private Conversation chat(UUID... members) {
        var value = pe.edu.vallegrande.vgmsnotifications.support.DomainFixtures.conversation();
        value.setId(UUID.randomUUID());
        value.setTenantId(school);
        value.setCreatedBy(members[members.length - 1]);
        value.setParticipants(List.of(members));
        value.setIsActive(true);
        when(conversations.findByTenantIdAndId(school, value.getId())).thenReturn(Mono.just(value));
        return value;
    }

    private ConversationContact person(UUID id, String role, UUID tenant, boolean active) {
        return new ConversationContact(id, "Nombre", "Registrado", role, null, tenant, active);
    }

    @Test
    void parentContextIncludesOnlyOwnApprovedActiveSchoolChildren() {
        authenticate("PARENT");
        institution();
        UUID peer = UUID.randomUUID(), teacher = UUID.randomUUID(), child = UUID.randomUUID();
        UUID foreign = UUID.randomUUID(), inactive = UUID.randomUUID(), pending = UUID.randomUUID();
        var chat = chat(parent, peer, teacher);
        when(users.getConversationContact(parent)).thenReturn(Mono.just(person(parent, "PARENT", school, true)));
        when(users.getConversationContact(peer)).thenReturn(Mono.just(person(peer, "PARENT", school, true)));
        when(users.getConversationContact(teacher)).thenReturn(Mono.just(person(teacher, "TEACHER", school, true)));
        when(users.getConversationContact(child)).thenReturn(Mono.just(person(child, "STUDENT", school, true)));
        when(users.getConversationContact(foreign)).thenReturn(Mono.just(person(foreign, "STUDENT", UUID.randomUUID(), true)));
        when(users.getConversationContact(inactive)).thenReturn(Mono.just(person(inactive, "STUDENT", school, false)));
        when(users.getConversationChildren(parent)).thenReturn(Mono.just(List.of(
                new ConversationFamilyLink(parent, child, "MOTHER", true, FamilyLinkStatus.CREATED),
                new ConversationFamilyLink(parent, child, "MOTHER", true, FamilyLinkStatus.CREATED),
                new ConversationFamilyLink(parent, foreign, "MOTHER", false, FamilyLinkStatus.CREATED),
                new ConversationFamilyLink(parent, inactive, "MOTHER", false, FamilyLinkStatus.CREATED),
                new ConversationFamilyLink(parent, pending, "MOTHER", false, FamilyLinkStatus.PENDING))));

        StepVerifier.create(service.getContext(chat.getId())).assertNext(result -> {
            assertThat(result.conversationId()).isEqualTo(chat.getId());
            assertThat(result.participants()).hasSize(3);
            assertThat(result.participants().get(0).children()).extracting(ConversationChild::id).containsExactly(child);
            assertThat(result.participants().get(1).children()).isEmpty();
        }).verifyComplete();
        verify(users, never()).getConversationDirectoryUsers();
        verify(users, never()).getConversationDirectoryLinks();
        verify(users, never()).getConversationChildren(peer);
        verify(users, never()).getConversationContact(pending);
        verify(users).getConversationContact(child);
    }

    @Test
    void staffContextUsesSchoolDirectoryWithoutLoadingOtherTenantProfiles() {
        authenticate("TEACHER");
        institution();
        UUID peer = UUID.randomUUID(), child = UUID.randomUUID(), secondChild = UUID.randomUUID();
        var chat = chat(parent, peer);
        when(users.getConversationDirectoryUsers()).thenReturn(Mono.just(List.of(
                person(parent, "TEACHER", school, true), person(peer, "PARENT", school, true),
                person(child, "STUDENT", school, true), person(secondChild, "STUDENT", school, true))));
        when(users.getConversationDirectoryLinks()).thenReturn(Mono.just(List.of(
                new ConversationFamilyLink(peer, child, "FATHER", true, FamilyLinkStatus.CREATED),
                new ConversationFamilyLink(peer, secondChild, "FATHER", false, FamilyLinkStatus.CREATED))));
        StepVerifier.create(service.getContext(chat.getId())).assertNext(result -> {
            assertThat(result.participants().get(0).children()).isEmpty();
            assertThat(result.participants().get(1).children()).extracting(ConversationChild::id)
                    .containsExactlyInAnyOrder(child, secondChild);
        }).verifyComplete();
        verify(users, never()).getConversationContact(any());
        verify(users, never()).getConversationChildren(any());
    }

    @Test
    void foreignParticipantProfileCannotBeIncludedInContext() {
        authenticate("PARENT");
        institution();
        var chat = chat(parent);
        when(users.getConversationContact(parent)).thenReturn(Mono.just(person(parent, "PARENT", UUID.randomUUID(), true)));
        when(users.getConversationChildren(parent)).thenReturn(Mono.just(List.of()));
        StepVerifier.create(service.getContext(chat.getId())).expectErrorMatches(error -> error instanceof BusinessException business
                        && business.reason() == FailureReason.ACCESS_DENIED).verify();
        verify(academics, never()).enrich(any());
    }

    @Test
    void nonManagerCannotReadDeletedConversationContext() {
        authenticate("PARENT");
        var chat = chat(parent, UUID.randomUUID());
        chat.setIsActive(false);
        StepVerifier.create(service.getContext(chat.getId())).expectErrorMatches(error -> error instanceof BusinessException business
                        && business.reason() == FailureReason.ACCESS_DENIED).verify();
        verifyNoInteractions(users, institutions);
    }

    @Test
    void currentInstitutionComesFromVerifiedScope() {
        authenticate("PARENT");
        institution();
        StepVerifier.create(service.getCurrentInstitution()).assertNext(value -> assertThat(value.id()).isEqualTo(school))
                .verifyComplete();
        verifyNoInteractions(users, conversations);
    }

    @Test
    void invalidDirectoryBoundsAreRejectedBeforeRemoteQueries() {
        StepVerifier.create(service.getDirectory(null, 0)).expectError().verify();
        StepVerifier.create(service.getDirectory(null, 51)).expectError().verify();
        StepVerifier.create(service.getDirectory("x".repeat(101), 50)).expectError().verify();
        StepVerifier.create(service.getDirectory("name\nother", 50)).expectError().verify();
        StepVerifier.create(service.getContext(new UUID(0, 0))).expectError().verify();
        StepVerifier.create(service.getContext(null)).expectError().verify();
        verifyNoInteractions(users, institutions, caller);
    }

    @Test
    void inactiveInstitutionDoesNotOfferNewConversationParticipants() {
        authenticate("TEACHER");
        when(institutions.getInstitution(school)).thenReturn(Mono.just(new InstitutionProfile(
                school, "TEST", "Institución", null, null, null, null, null, null, false)));
        when(users.getConversationDirectoryUsers()).thenReturn(Mono.just(List.of()));
        when(users.getConversationDirectoryLinks()).thenReturn(Mono.just(List.of()));
        StepVerifier.create(service.getDirectory(null, 50))
                .expectErrorMatches(error -> error instanceof BusinessException business
                        && business.reason() == FailureReason.CONFLICT).verify();
    }
}
