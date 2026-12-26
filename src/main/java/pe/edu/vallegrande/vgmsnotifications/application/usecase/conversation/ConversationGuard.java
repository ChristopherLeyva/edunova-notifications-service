package pe.edu.vallegrande.vgmsnotifications.application.usecase.conversation;

import pe.edu.vallegrande.vgmsnotifications.domain.vo.AuditOutcome;
import java.time.Instant;
import java.util.Objects;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicReference;
import java.util.function.Supplier;
import org.slf4j.Logger;
import pe.edu.vallegrande.vgmsnotifications.domain.model.BusinessErrors;
import pe.edu.vallegrande.vgmsnotifications.domain.model.Conversation;
import pe.edu.vallegrande.vgmsnotifications.domain.model.ConversationAccessPolicy;
import pe.edu.vallegrande.vgmsnotifications.domain.model.ConversationMessage;
import pe.edu.vallegrande.vgmsnotifications.domain.model.NotificationLimits;
import pe.edu.vallegrande.vgmsnotifications.domain.port.out.CallerClientPort;
import pe.edu.vallegrande.vgmsnotifications.domain.port.out.CallerClientPort.Caller;
import pe.edu.vallegrande.vgmsnotifications.domain.port.out.ConversationMessageRepositoryPort;
import pe.edu.vallegrande.vgmsnotifications.domain.port.out.ConversationRepositoryPort;
import reactor.core.publisher.Mono;

/** Identidad verificada, acceso a conversaciones y auditoría de cada mutación del chat. */
public class ConversationGuard {

    private static final Object MUTATION_AUDIT_CONTEXT = new Object();

    private final ConversationRepositoryPort conversationRepo;
    private final ConversationMessageRepositoryPort messageRepo;
    private final CallerClientPort identityProvider;
    private final BusinessErrors failures;
    private final Logger log;

    public ConversationGuard(ConversationRepositoryPort conversationRepo, ConversationMessageRepositoryPort messageRepo,
                             CallerClientPort identityProvider, BusinessErrors failures, Logger log) {
        this.conversationRepo = conversationRepo;
        this.messageRepo = messageRepo;
        this.identityProvider = identityProvider;
        this.failures = failures;
        this.log = log;
    }

    /** Un resultado por suscripción, incluidas fallas de validación, de permisos y cancelaciones. */
    public <T> Mono<T> auditMutation(String action, UUID resource, Supplier<Mono<T>> operation) {
        return Mono.deferContextual(context -> {
            var actor = new AtomicReference<Caller>();
            var outcome = new AtomicReference<>(AuditOutcome.CANCELLED);
            var recordedResource = new AtomicReference<>(resource);
            String supplied = context.getOrDefault("correlationId", "");
            String correlation = supplied.matches(NotificationLimits.CORRELATION_ID_PATTERN) ? supplied : UUID.randomUUID().toString();
            return Mono.defer(operation)
                    .doOnSuccess(value -> {
                        recordResource(value, recordedResource);
                        outcome.set(AuditOutcome.SUCCESS);
                    })
                    .doOnError(error -> outcome.set(AuditOutcome.FAILED))
                    .doFinally(signal -> logMutation(correlation, action, actor.get(), recordedResource.get(),
                            outcome.get(), signal.name()))
                    .contextWrite(available -> available.put(MUTATION_AUDIT_CONTEXT, actor));
        });
    }

    private static void recordResource(Object value, AtomicReference<UUID> recordedResource) {
        if (value instanceof Conversation conversation) recordedResource.set(conversation.getId());
        if (value instanceof ConversationMessage message) recordedResource.set(message.getId());
    }

    private void logMutation(String correlation, String action, Caller verified, UUID resource, pe.edu.vallegrande.vgmsnotifications.domain.vo.AuditOutcome outcome, String signal) {
        log.info("Conversation mutation timestamp={} correlationId={} action={} actor={} tenant={} resource={} outcome={} signal={}",
                Instant.now(), correlation, action,
                verified == null ? "anonymous" : verified.userId(),
                verified == null || !verified.hasTenant() ? "none" : verified.tenantId(),
                resource == null ? "new" : resource, outcome, signal);
    }

    /** Deja al actor verificado disponible para la auditoría de la mutación en curso. */
    public Mono<Caller> recordAuditActor(Mono<Caller> identity) {
        return identity.flatMap(actor -> Mono.deferContextual(context -> {
            if (context.hasKey(MUTATION_AUDIT_CONTEXT)) {
                context.<AtomicReference<Caller>>get(MUTATION_AUDIT_CONTEXT).set(actor);
            }
            return Mono.just(actor);
        }));
    }

    public Mono<Caller> verifiedActor(UUID actorUserId) {
        return scopedActor().flatMap(actor -> requireOwnIdentity(actor.userId(), actorUserId).thenReturn(actor));
    }

    /** Solo el contexto verificado del llamante aporta identidad e institución. */
    public Mono<Caller> scopedActor() {
        return recordAuditActor(identityProvider.requireAuthenticated())
                .filter(actor -> actor.userId() != null && actor.hasTenant())
                .switchIfEmpty(Mono.error(failures.forbidden("Se requiere identidad e institución verificadas")));
    }

    /** El userId que viaja en la petición no sustituye a la identidad autenticada. */
    public Mono<Void> requireOwnIdentity(UUID actorUserId, UUID requestedId) {
        if (requestedId == null) {
            return Mono.error(failures.invalid("Falta el identificador de usuario"));
        }
        return requestedId.equals(actorUserId)
                ? Mono.empty()
                : Mono.error(failures.forbidden("Solo puedes consultar o modificar tu propia bandeja"));
    }

    public Mono<Conversation> authorizedConversation(Caller actor, UUID id, boolean includeDeleted, boolean lock) {
        return (lock ? conversationRepo.findByIdForUpdate(id) : conversationRepo.findById(id))
                .filter(conversation -> ConversationAccessPolicy.canParticipate(actor.userId(), actor.tenantId(), conversation))
                .switchIfEmpty(Mono.error(failures.notFound("Conversación no disponible")))
                .flatMap(conversation -> !includeDeleted && isDeleted(conversation)
                        ? Mono.error(failures.conflict("La conversación está eliminada; restaúrala para continuar"))
                        : Mono.just(conversation));
    }

    /** Conocer el identificador de una conversación no habilita a leerla ni a escribir en ella. */
    public Mono<Void> requireParticipation(Caller actor, UUID conversationId) {
        return authorizedConversation(actor, conversationId, false, false).then();
    }

    public boolean isDeleted(Conversation conversation) {
        return conversation.getDeletedAt() != null || Boolean.FALSE.equals(conversation.getIsActive());
    }

    public boolean canManage(Caller actor, Conversation conversation) {
        return ConversationAccessPolicy.canManage(actor.userId(), actor.role(), conversation);
    }

    public Mono<Void> requireManager(Caller actor, Conversation conversation) {
        return canManage(actor, conversation) ? Mono.empty()
                : Mono.error(failures.forbidden("Solo un gestor participante puede modificar esta conversación"));
    }

    public Mono<Void> requireMessageManager(Caller actor, Conversation conversation, ConversationMessage message) {
        return actor.userId().equals(message.getSenderUserId()) || canManage(actor, conversation)
                ? Mono.empty() : Mono.error(failures.forbidden("No puedes modificar este mensaje"));
    }

    public Mono<ConversationMessage> requireMessage(Conversation conversation, UUID messageId) {
        return messageRepo.findById(conversation.getId(), messageId)
                .filter(message -> Objects.equals(conversation.getTenantId(), message.getTenantId()))
                .switchIfEmpty(Mono.error(failures.notFound("Mensaje no disponible en esta conversación")));
    }
}
