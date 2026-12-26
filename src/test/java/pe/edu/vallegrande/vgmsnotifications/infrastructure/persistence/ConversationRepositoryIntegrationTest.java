package pe.edu.vallegrande.vgmsnotifications.infrastructure.persistence;

import org.junit.jupiter.api.Test;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.ActiveProfiles;
import reactor.test.StepVerifier;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;

@SpringBootTest
@ActiveProfiles("test")
@TestDatabaseAvailable
class ConversationRepositoryIntegrationTest extends IntegrationTest {

    @org.springframework.beans.factory.annotation.Autowired
    private pe.edu.vallegrande.vgmsnotifications.domain.port.out.ConversationRepositoryPort conversations;

    @Test
    void lastMessageTimestampSurvivesReloadAndCannotBeListedInAnotherSchool() {
        UUID school = UUID.randomUUID(), parent = UUID.randomUUID();
        var conversation = pe.edu.vallegrande.vgmsnotifications.support.DomainFixtures.conversation();
        conversation.setTitle("Seguimiento familiar");
        conversation.setType("direct");
        conversation.setCreatedBy(parent);
        conversation.setParticipants(java.util.List.of(parent));
        conversation.setTenantId(school);
        conversations.save(conversation).contextWrite(context -> context.put(
                pe.edu.vallegrande.vgmsnotifications.infrastructure.security.RequestTenant.KEY, school)).block();
        java.time.LocalDateTime sent = java.time.LocalDateTime.of(2026, 10, 25, 10, 30);
        conversation.setLastMessageAt(sent);
        conversation.setLastMessagePreview("Su hijo registró una falta");
        conversations.save(conversation).contextWrite(context -> context.put(
                pe.edu.vallegrande.vgmsnotifications.infrastructure.security.RequestTenant.KEY, school)).block();
        assertThat(conversations.findById(conversation.getId()).contextWrite(context -> context.put(
                pe.edu.vallegrande.vgmsnotifications.infrastructure.security.RequestTenant.KEY, school)).block().getLastMessageAt()).isEqualTo(sent);
        assertThat(conversations.findByTenantIdAndParticipant(UUID.randomUUID(), parent).collectList().block()).isEmpty();
    }

    @Test
    void shouldSaveAndFindConversation() {
        UUID convId = UUID.randomUUID();
        UUID createdBy = UUID.randomUUID();
        UUID participant1 = UUID.randomUUID();
        UUID participant2 = UUID.randomUUID();

        insertConversation(convId, "Test Conversation", "group", createdBy, new UUID[]{participant1, participant2}, true);

        db.sql("SELECT * FROM conversations WHERE id = $1")
                .bind(0, convId)
                .map((row, meta) -> row.get("title", String.class))
                .one()
                .as(StepVerifier::create)
                .assertNext(title -> assertThat(title).isEqualTo("Test Conversation"))
                .verifyComplete();
    }

    @Test
    void shouldSaveAndFindMessage() {
        UUID convId = UUID.randomUUID();
        UUID createdBy = UUID.randomUUID();

        insertConversation(convId, "Msg Conversation", "direct", createdBy, new UUID[]{createdBy}, true);

        UUID msgId = UUID.randomUUID();
        UUID senderId = UUID.randomUUID();

        db.sql("INSERT INTO conversation_messages (id, conversation_id, sender_user_id, sender_name, body, is_read, created_at, tenant_id) " +
                        "VALUES ($1,$2,$3,$4,$5,$6,$7,(SELECT tenant_id FROM conversations WHERE id=$2))")
                .bind(0, msgId)
                .bind(1, convId)
                .bind(2, senderId)
                .bind(3, "Test User")
                .bind(4, "Hello World")
                .bind(5, false)
                .bind(6, java.time.LocalDateTime.now(java.time.ZoneId.of("America/Lima")))
                .then()
                .block();

        db.sql("SELECT body FROM conversation_messages WHERE id = $1")
                .bind(0, msgId)
                .map(row -> row.get("body", String.class))
                .one()
                .as(StepVerifier::create)
                .assertNext(body -> assertThat(body).isEqualTo("Hello World"))
                .verifyComplete();
    }

    @Test
    void shouldSoftDeleteConversation() {
        UUID convId = UUID.randomUUID();
        UUID createdBy = UUID.randomUUID();

        insertConversation(convId, "Delete Me", "direct", createdBy, new UUID[]{createdBy}, true);

        db.sql("UPDATE conversations SET is_active = false, updated_at = NOW() WHERE id = $1")
                .bind(0, convId)
                .then()
                .block();

        db.sql("SELECT is_active FROM conversations WHERE id = $1")
                .bind(0, convId)
                .map(row -> row.get("is_active", Boolean.class))
                .one()
                .as(StepVerifier::create)
                .assertNext(isActive -> assertThat(isActive).isFalse())
                .verifyComplete();
    }

    @Test
    void shouldFilterActiveConversations() {
        UUID createdBy = UUID.randomUUID();

        insertConversation(UUID.randomUUID(), "Active Conv", "direct", createdBy, new UUID[]{createdBy}, true);

        insertConversation(UUID.randomUUID(), "Deleted Conv", "direct", createdBy, new UUID[]{createdBy}, false);

        db.sql("SELECT COUNT(*) FROM conversations c WHERE EXISTS (SELECT 1 FROM conversation_participants p WHERE p.conversation_id=c.id AND p.tenant_id=c.tenant_id AND p.participant_user_id=$1) AND c.is_active = true")
                .bind(0, createdBy)
                .map(row -> row.get(0, Long.class))
                .one()
                .as(StepVerifier::create)
                .assertNext(count -> assertThat(count).isEqualTo(1L))
                .verifyComplete();
    }
    @Test
    void normalizedMembersKeepOrderAndFailedReplacementRollsBack() {
        UUID tenant = UUID.randomUUID(), actor = UUID.randomUUID(), other = UUID.randomUUID();
        var conversation = pe.edu.vallegrande.vgmsnotifications.support.DomainFixtures.conversation();
        conversation.setTitle("Atomic membership");
        conversation.setType("direct");
        conversation.setCreatedBy(actor);
        conversation.setTenantId(tenant);
        conversation.setParticipants(java.util.List.of(other, actor));
        java.util.function.Function<reactor.util.context.Context,reactor.util.context.Context> scope =
                context -> context.put(pe.edu.vallegrande.vgmsnotifications.infrastructure.security.RequestTenant.KEY,tenant);
        conversations.save(conversation).contextWrite(scope).block();
        assertThat(conversations.findDirectBetween(tenant,actor,other).block().getParticipants()).containsExactly(other,actor);
        UUID anotherParent = UUID.randomUUID();
        var conflicting = pe.edu.vallegrande.vgmsnotifications.domain.model.Conversation.create(
                "Existing pair", "direct", actor, java.util.List.of(actor, anotherParent), tenant,
                java.time.LocalDateTime.now(java.time.ZoneId.of("America/Lima")));
        conversations.save(conflicting).contextWrite(scope).block();
        conversation.setTitle("Should roll back");
        conversation.setParticipants(java.util.List.of(actor, anotherParent));
        StepVerifier.create(conversations.save(conversation).contextWrite(scope))
                .expectError(org.springframework.dao.DataIntegrityViolationException.class).verify();
        var reloaded = conversations.findById(conversation.getId()).contextWrite(scope).block();
        assertThat(reloaded.getTitle()).isEqualTo("Atomic membership");
        assertThat(reloaded.getParticipants()).containsExactly(other,actor);
        assertThat(conversations.findByTenantIdAndParticipant(UUID.randomUUID(),actor).collectList().block()).isEmpty();
    }

    private void insertConversation(UUID id, String title, String type, UUID actor, UUID[] members, boolean active) {
        UUID tenant = UUID.randomUUID();
        db.sql("INSERT INTO conversations(id,tenant_id,title,type,created_by,is_active) VALUES ($1,$2,$3,$4,$5,$6)")
                .bind(0,id).bind(1,tenant).bind(2,title).bind(3,type).bind(4,actor).bind(5,active).then().block();
        for (int position=0; position<members.length; position++) {
            db.sql("INSERT INTO conversation_participants(conversation_id,tenant_id,participant_user_id,position) VALUES ($1,$2,$3,$4)")
                    .bind(0,id).bind(1,tenant).bind(2,members[position]).bind(3,position).then().block();
        }
    }

}
