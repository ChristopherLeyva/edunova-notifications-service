package pe.edu.vallegrande.vgmsnotifications.infrastructure.persistence;

import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import pe.edu.vallegrande.vgmsnotifications.domain.model.Conversation;
import pe.edu.vallegrande.vgmsnotifications.domain.port.out.ConversationRepositoryPort;
import pe.edu.vallegrande.vgmsnotifications.infrastructure.security.RequestTenant;

import static org.assertj.core.api.Assertions.assertThat;

@TestDatabaseAvailable
class ConversationTenantPersistenceIntegrationTest extends IntegrationTest {
    @Autowired ConversationRepositoryPort conversations;

    @Test
    void twoInstitutionsCannotReadDeleteOrRestoreEachOthersPersistedConversations() {
        UUID schoolA = UUID.randomUUID(), schoolB = UUID.randomUUID();
        Conversation a = create(schoolA), b = create(schoolB);
        assertThat(conversations.findById(b.getId()).contextWrite(context -> context.put(RequestTenant.KEY, schoolA)).block())
                .isNull();
        assertThat(conversations.findById(a.getId()).contextWrite(context -> context.put(RequestTenant.KEY, schoolB)).block())
                .isNull();
        assertThat(conversations.setDeleted(b.getId(), a.getCreatedBy(), true)
                .contextWrite(context -> context.put(RequestTenant.KEY, schoolA)).block()).isNull();
        assertThat(conversations.setDeleted(a.getId(), b.getCreatedBy(), false)
                .contextWrite(context -> context.put(RequestTenant.KEY, schoolB)).block()).isNull();
        Conversation persistedA = conversations.findById(a.getId())
                .contextWrite(context -> context.put(RequestTenant.KEY, schoolA)).block();
        Conversation persistedB = conversations.findById(b.getId())
                .contextWrite(context -> context.put(RequestTenant.KEY, schoolB)).block();
        assertThat(persistedA.getTitle()).isEqualTo("Institution A or B private conversation");
        assertThat(persistedB.getTitle()).isEqualTo("Institution A or B private conversation");
        assertThat(persistedA.getIsActive()).isTrue();
        assertThat(persistedB.getIsActive()).isTrue();
        assertThat(persistedA.getDeletedAt()).isNull();
        assertThat(persistedB.getDeletedAt()).isNull();
    }

    @Autowired
    pe.edu.vallegrande.vgmsnotifications.domain.port.out.ConversationMessageRepositoryPort messages;

    @Test
    void insertsRequireVerifiedTenantAndRejectForeignConversation() {
        UUID school = UUID.randomUUID();
        var unscoped = pe.edu.vallegrande.vgmsnotifications.support.DomainFixtures.conversation();
        unscoped.setTitle("Unscoped");
        unscoped.setType("direct");
        unscoped.setCreatedBy(UUID.randomUUID());
        reactor.test.StepVerifier.create(conversations.save(unscoped))
                .expectError(org.springframework.security.access.AccessDeniedException.class).verify();

        var own = create(school);
        UUID other = UUID.randomUUID();
        var foreign = pe.edu.vallegrande.vgmsnotifications.domain.model.ConversationMessage.create(
                own.getId(), own.getCreatedBy(), null, "Must not cross institutions", other, null,
                java.time.LocalDateTime.now(java.time.ZoneId.of("America/Lima")));
        reactor.test.StepVerifier.create(messages.save(foreign)
                        .contextWrite(context -> context.put(RequestTenant.KEY, other)))
                .expectError(pe.edu.vallegrande.vgmsnotifications.domain.exception.NotificationNotFoundException.class).verify();
        assertThat(db.sql("SELECT count(*) FROM conversation_messages WHERE conversation_id=$1")
                .bind(0, own.getId()).map(row -> row.get(0, Long.class)).one().block()).isZero();

        own.setTenantId(other);
        reactor.test.StepVerifier.create(conversations.save(own)
                        .contextWrite(context -> context.put(RequestTenant.KEY, school)))
                .expectError(pe.edu.vallegrande.vgmsnotifications.domain.exception.NotificationNotFoundException.class).verify();
    }

    private Conversation create(UUID school) {
        var conversation = pe.edu.vallegrande.vgmsnotifications.support.DomainFixtures.conversation();
        conversation.setTitle("Institution A or B private conversation");
        conversation.setType("direct");
        conversation.setTenantId(school);
        conversation.setCreatedBy(UUID.randomUUID());
        conversation.setParticipants(List.of(conversation.getCreatedBy()));
        return conversations.save(conversation).contextWrite(context -> context.put(RequestTenant.KEY, school)).block();
    }
}
