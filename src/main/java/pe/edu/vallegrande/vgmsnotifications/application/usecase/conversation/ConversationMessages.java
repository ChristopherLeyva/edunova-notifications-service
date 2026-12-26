package pe.edu.vallegrande.vgmsnotifications.application.usecase.conversation;

import static pe.edu.vallegrande.vgmsnotifications.domain.model.NotificationDefaults.BUSINESS_ZONE;

import java.time.LocalDateTime;
import java.util.Objects;
import java.util.UUID;
import org.slf4j.Logger;
import pe.edu.vallegrande.vgmsnotifications.domain.model.BusinessErrors;
import pe.edu.vallegrande.vgmsnotifications.domain.model.Conversation;
import pe.edu.vallegrande.vgmsnotifications.domain.model.ConversationMessage;
import pe.edu.vallegrande.vgmsnotifications.domain.port.out.CallerClientPort.Caller;
import pe.edu.vallegrande.vgmsnotifications.domain.port.out.ConversationMessageRepositoryPort;
import pe.edu.vallegrande.vgmsnotifications.domain.port.out.ConversationRepositoryPort;
import pe.edu.vallegrande.vgmsnotifications.domain.port.out.UserClientPort;
import reactor.core.publisher.Flux;
import reactor.core.publisher.Mono;

/** Mensajes de una conversación: envío, lectura, edición, archivo y restauración. */
public class ConversationMessages {

    private final ConversationRepositoryPort conversationRepo;
    private final ConversationMessageRepositoryPort messageRepo;
    private final UserClientPort users;
    private final BusinessErrors failures;
    private final ConversationGuard guard;
    private final Logger log;

    public ConversationMessages(ConversationRepositoryPort conversationRepo, ConversationMessageRepositoryPort messageRepo,
                                UserClientPort users, BusinessErrors failures, ConversationGuard guard, Logger log) {
        this.conversationRepo = conversationRepo;
        this.messageRepo = messageRepo;
        this.users = users;
        this.failures = failures;
        this.guard = guard;
        this.log = log;
    }

    public Mono<ConversationMessage> send(UUID conversationId, UUID senderUserId, String body) {
        if (senderUserId == null) {
            return Mono.error(failures.invalid("senderUserId es obligatorio"));
        }
        if (body == null || body.isBlank() || body.length() > ConversationMessage.MAX_BODY_LENGTH) {
            return Mono.error(failures.invalid("body es obligatorio"));
        }
        return guard.scopedActor()
                .flatMap(actor -> guard.requireOwnIdentity(actor.userId(), senderUserId)
                        .then(guard.authorizedConversation(actor, conversationId, false, true))
                        .flatMap(conversation -> senderNameFrom(actor)
                                .flatMap(senderName -> saveNew(conversation, actor, senderName, body))))
                .doOnSuccess(message -> log.info("Mensaje enviado en conversación {}", conversationId));
    }

    private Mono<ConversationMessage> saveNew(Conversation conversation, Caller actor, String senderName, String body) {
        ConversationMessage message = ConversationMessage.create(conversation.getId(), actor.userId(), senderName,
                body, conversation.getTenantId(), ConversationMessage.CHAT_SOURCE, LocalDateTime.now(BUSINESS_ZONE));
        return messageRepo.save(message).flatMap(saved -> refreshSummary(conversation.getId(), actor, saved));
    }

    /**
     * Nombre visible del remitente, tomado del perfil verificado (el del cliente se ignora).
     * Un perfil sin nombre usa el nombre anónimo; un fallo del servicio de usuarios se propaga.
     */
    private Mono<String> senderNameFrom(Caller actor) {
        return users.getUserForAuthorization(actor.userId())
                .map(profile -> profile.displayName(ConversationMessage.ANONYMOUS_SENDER))
                .defaultIfEmpty(ConversationMessage.ANONYMOUS_SENDER);
    }

    public Flux<ConversationMessage> list(UUID conversationId, UUID actorUserId, boolean deleted) {
        return guard.verifiedActor(actorUserId).flatMapMany(actor -> deleted
                ? listDeleted(actor, conversationId)
                : guard.requireParticipation(actor, conversationId)
                        .thenMany(Flux.defer(() -> messageRepo.findByConversationId(conversationId))));
    }

    private Flux<ConversationMessage> listDeleted(Caller actor, UUID conversationId) {
        return guard.authorizedConversation(actor, conversationId, false, false).flatMapMany(conversation ->
                messageRepo.findDeletedByConversationId(conversationId)
                        .filter(message -> Objects.equals(conversation.getTenantId(), message.getTenantId()))
                        .filter(message -> actor.userId().equals(message.getSenderUserId()) || guard.canManage(actor, conversation)));
    }

    public Mono<Void> markRead(UUID conversationId, UUID userId) {
        return guard.scopedActor()
                .flatMap(actor -> guard.requireOwnIdentity(actor.userId(), userId)
                        .then(Mono.defer(() -> guard.authorizedConversation(actor, conversationId, false, false)))
                        .then(Mono.defer(() -> messageRepo.markAllAsRead(conversationId, actor.userId()).then())));
    }

    public Mono<ConversationMessage> edit(UUID conversationId, UUID messageId, String body) {
        if (body == null || body.isBlank() || body.trim().length() > ConversationMessage.MAX_BODY_LENGTH) {
            return Mono.error(failures.invalid("El mensaje debe contener entre 1 y "
                    + ConversationMessage.MAX_BODY_LENGTH + " caracteres"));
        }
        return guard.scopedActor().flatMap(actor ->
                guard.authorizedConversation(actor, conversationId, false, true).flatMap(conversation ->
                        guard.requireMessage(conversation, messageId)
                                .flatMap(message -> applyEdit(conversationId, actor, message, body))));
    }

    private Mono<ConversationMessage> applyEdit(UUID conversationId, Caller actor, ConversationMessage message, String body) {
        if (!actor.userId().equals(message.getSenderUserId())) {
            return Mono.error(failures.forbidden("Solo puedes editar tus propios mensajes"));
        }
        if (message.getDeletedAt() != null) {
            return Mono.error(failures.conflict("Restaura el mensaje antes de editarlo"));
        }
        message.edit(body, actor.userId(), LocalDateTime.now(BUSINESS_ZONE));
        return messageRepo.save(message).flatMap(saved -> refreshSummary(conversationId, actor, saved));
    }

    public Mono<Void> delete(UUID conversationId, UUID messageId, UUID actorUserId) {
        return managedMessage(conversationId, messageId, actorUserId).flatMap(access -> {
            if (access.message().getDeletedAt() != null) return Mono.empty();
            return messageRepo.setDeleted(conversationId, messageId, access.actor().userId(), true)
                    .doOnSuccess(saved -> log.info("Mensaje archivado id={} conversación={} actor={}",
                            messageId, conversationId, access.actor().userId()))
                    .then(conversationRepo.refreshMessageSummary(conversationId, access.actor().userId()));
        });
    }

    public Mono<ConversationMessage> restore(UUID conversationId, UUID messageId, UUID actorUserId) {
        return managedMessage(conversationId, messageId, actorUserId).flatMap(access -> {
            if (access.message().getDeletedAt() == null) return Mono.just(access.message());
            return messageRepo.setDeleted(conversationId, messageId, access.actor().userId(), false)
                    .doOnSuccess(saved -> log.info("Mensaje restaurado id={} conversación={} actor={}",
                            messageId, conversationId, access.actor().userId()))
                    .flatMap(saved -> refreshSummary(conversationId, access.actor(), saved));
        });
    }

    /** Mensaje que el actor puede archivar o restaurar: es su autor o gestiona la conversación. */
    private Mono<MessageAccess> managedMessage(UUID conversationId, UUID messageId, UUID actorUserId) {
        return guard.verifiedActor(actorUserId).flatMap(actor ->
                guard.authorizedConversation(actor, conversationId, false, true).flatMap(conversation ->
                        guard.requireMessage(conversation, messageId).flatMap(message ->
                                guard.requireMessageManager(actor, conversation, message)
                                        .thenReturn(new MessageAccess(actor, message)))));
    }

    private Mono<ConversationMessage> refreshSummary(UUID conversationId, Caller actor, ConversationMessage saved) {
        return conversationRepo.refreshMessageSummary(conversationId, actor.userId()).thenReturn(saved);
    }

    private record MessageAccess(Caller actor, ConversationMessage message) { }
}
