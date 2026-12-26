package pe.edu.vallegrande.vgmsnotifications.application.usecase.conversation;

import static pe.edu.vallegrande.vgmsnotifications.domain.model.NotificationDefaults.BUSINESS_ZONE;

import java.nio.ByteBuffer;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.time.LocalDateTime;
import java.util.Arrays;
import java.util.HashSet;
import java.util.LinkedHashSet;
import java.util.UUID;
import java.util.stream.Collectors;
import org.slf4j.Logger;
import pe.edu.vallegrande.vgmsnotifications.domain.model.BusinessErrors;
import pe.edu.vallegrande.vgmsnotifications.domain.model.Conversation;
import pe.edu.vallegrande.vgmsnotifications.domain.model.ConversationAccessPolicy;
import pe.edu.vallegrande.vgmsnotifications.domain.port.out.CallerClientPort;
import pe.edu.vallegrande.vgmsnotifications.domain.port.out.CallerClientPort.Caller;
import pe.edu.vallegrande.vgmsnotifications.domain.port.out.ConversationRepositoryPort;
import pe.edu.vallegrande.vgmsnotifications.domain.port.out.InstitutionClientPort;
import pe.edu.vallegrande.vgmsnotifications.domain.port.out.TenantScopeClientPort;
import pe.edu.vallegrande.vgmsnotifications.domain.port.out.UserClientPort;
import reactor.core.publisher.Flux;
import reactor.core.publisher.Mono;

/** Alta idempotente de conversaciones: valida creador, sede y participantes antes de persistir. */
public class ConversationCreation {

    private final ConversationRepositoryPort conversationRepo;
    private final UserClientPort users;
    private final CallerClientPort identityProvider;
    private final BusinessErrors failures;
    private final TenantScopeClientPort tenantScope;
    private final InstitutionClientPort institutions;
    private final ConversationGuard guard;
    private final Logger log;

    public ConversationCreation(ConversationRepositoryPort conversationRepo, UserClientPort users,
                                CallerClientPort identityProvider, BusinessErrors failures,
                                TenantScopeClientPort tenantScope, InstitutionClientPort institutions,
                                ConversationGuard guard, Logger log) {
        this.conversationRepo = conversationRepo;
        this.users = users;
        this.identityProvider = identityProvider;
        this.failures = failures;
        this.tenantScope = tenantScope;
        this.institutions = institutions;
        this.guard = guard;
        this.log = log;
    }

    public Mono<Conversation> create(String title, String type, UUID createdBy, UUID[] participants, String idempotencyKey) {
        return Mono.defer(() -> {
            validateInput(title, type, createdBy, participants, idempotencyKey);
            return guard.recordAuditActor(identityProvider.resolveWithTenant()).flatMap(actor ->
                    requireCreator(actor).then(guard.requireOwnIdentity(actor.userId(), createdBy))
                            .then(tenantScope.requireTenantId())
                            .flatMap(tenantId -> validateScope(actor, createdBy, participants, tenantId)
                                    .then(Mono.defer(() -> persist(actor, tenantId,
                                            build(title, type, actor, participants, tenantId), idempotencyKey)))));
        });
    }

    private void validateInput(String title, String type, UUID createdBy, UUID[] participants, String idempotencyKey) {
        if (createdBy == null || participants == null || participants.length == 0
                || participants.length > Conversation.MAX_PARTICIPANTS
                || title == null || title.isBlank() || title.length() > Conversation.MAX_TITLE_LENGTH
                || (type != null && (type.isBlank() || type.length() > Conversation.MAX_TYPE_LENGTH))
                || (idempotencyKey != null && !pe.edu.vallegrande.vgmsnotifications.domain.model.NotificationLimits.isIdempotencyKey(idempotencyKey))) {
            throw failures.invalid("El creador y los participantes son obligatorios");
        }
    }

    private Mono<Void> requireCreator(Caller actor) {
        return ConversationAccessPolicy.canBrowseFamilies(actor.role())
                ? Mono.empty() : Mono.error(failures.forbidden("Solo el personal autorizado puede iniciar conversaciones"));
    }

    private Mono<Void> validateScope(Caller actor, UUID createdBy, UUID[] participants, UUID tenantId) {
        return institutions.getInstitution(tenantId)
                .filter(institution -> tenantId.equals(institution.id()) && institution.active())
                .switchIfEmpty(Mono.error(failures.conflict("La institución no está disponible para crear conversaciones")))
                .then(validateParticipants(actor, createdBy, participants, tenantId));
    }

    /** Todo invitado pertenece a la sede efectiva, también en administración global. */
    private Mono<Void> validateParticipants(Caller actor, UUID creator, UUID[] participants, UUID tenantId) {
        if (!actor.isGlobalAdmin() && !actor.hasTenant()) {
            return Mono.error(failures.forbidden("Necesitas una sede para crear una conversación"));
        }
        return Flux.fromArray(participants)
                .filter(participant -> !creator.equals(participant))
                .concatMap(participant -> users.getUserForAuthorization(participant)
                        .filter(profile -> profile.active() && participant.equals(profile.id())
                                && tenantId.toString().equals(profile.tenantId()))
                        .switchIfEmpty(Mono.error(failures.forbidden("Participante no disponible en tu sede"))))
                .then();
    }

    private static Conversation build(String title, String type, Caller actor, UUID[] participants, UUID tenantId) {
        return Conversation.create(title.trim(), type != null ? type : Conversation.DEFAULT_TYPE, actor.userId(),
                Arrays.asList(normalizeParticipants(actor.userId(), participants)), tenantId, LocalDateTime.now(BUSINESS_ZONE));
    }

    private static UUID[] normalizeParticipants(UUID creator, UUID[] participants) {
        LinkedHashSet<UUID> members = new LinkedHashSet<>(Arrays.asList(participants));
        members.add(creator);
        return members.toArray(UUID[]::new);
    }

    private Mono<Conversation> persist(Caller actor, UUID tenantId, Conversation conv, String idempotencyKey) {
        UUID creationId = creationIdentity(tenantId + ":" + actor.userId() + ":" + creationToken(conv, idempotencyKey));
        return conversationRepo.createIfAbsent(creationId, conv)
                .filter(existing -> sameConversation(actor, tenantId, conv, existing))
                .switchIfEmpty(Mono.error(failures.conflict("La creación ya existe con otro contenido o requiere restauración")))
                .doOnSuccess(created -> log.info("Conversation creation actor={} tenant={} conversation={}",
                        actor.userId(), tenantId, created.getId()));
    }

    /** Sin clave explícita, el mismo contenido identifica la misma creación. */
    private static String creationToken(Conversation conv, String idempotencyKey) {
        if (idempotencyKey != null) return "key:" + idempotencyKey;
        String members = conv.getParticipants().stream().map(UUID::toString).sorted().collect(Collectors.joining(","));
        return "content:" + conv.getTitle().length() + ":" + conv.getTitle() + ":" + conv.getType() + ":" + members;
    }

    private static boolean sameConversation(Caller actor, UUID tenantId, Conversation requested, Conversation existing) {
        return actor.userId().equals(existing.getCreatedBy())
                && tenantId.equals(existing.getTenantId())
                && requested.getTitle().equals(existing.getTitle()) && requested.getType().equals(existing.getType())
                && new HashSet<>(requested.getParticipants()).equals(new HashSet<>(existing.getParticipants()))
                && existing.getDeletedAt() == null && !Boolean.FALSE.equals(existing.getIsActive());
    }

    /** Identidad estable del agregado; nunca se usa como credencial de autorización. */
    private static UUID creationIdentity(String value) {
        try {
            byte[] digest = MessageDigest.getInstance("SHA-256").digest(value.getBytes(StandardCharsets.UTF_8));
            var bytes = ByteBuffer.wrap(digest);
            return new UUID((bytes.getLong() & 0xffffffffffff0fffL) | 0x0000000000008000L,
                    (bytes.getLong() & 0x3fffffffffffffffL) | 0x8000000000000000L);
        } catch (NoSuchAlgorithmException impossible) {
            throw new IllegalStateException("No se pudo preparar la identidad de creación", impossible);
        }
    }

}
