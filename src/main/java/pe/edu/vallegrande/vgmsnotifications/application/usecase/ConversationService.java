package pe.edu.vallegrande.vgmsnotifications.application.usecase;

import static pe.edu.vallegrande.vgmsnotifications.domain.model.NotificationDefaults.BUSINESS_ZONE;

import pe.edu.vallegrande.vgmsnotifications.application.usecase.conversation.ConversationCreation;
import pe.edu.vallegrande.vgmsnotifications.application.usecase.conversation.ConversationGuard;
import pe.edu.vallegrande.vgmsnotifications.application.usecase.conversation.ConversationMessages;
import pe.edu.vallegrande.vgmsnotifications.domain.port.in.ManageConversationsUseCase;
import pe.edu.vallegrande.vgmsnotifications.domain.port.out.ConversationMessageRepositoryPort;
import pe.edu.vallegrande.vgmsnotifications.domain.port.out.ConversationRepositoryPort;
import pe.edu.vallegrande.vgmsnotifications.domain.model.BusinessErrors;
import pe.edu.vallegrande.vgmsnotifications.domain.port.out.CallerClientPort;
import pe.edu.vallegrande.vgmsnotifications.domain.port.out.CallerClientPort.Caller;
import pe.edu.vallegrande.vgmsnotifications.domain.port.out.UserClientPort;
import pe.edu.vallegrande.vgmsnotifications.domain.model.Conversation;
import pe.edu.vallegrande.vgmsnotifications.domain.model.ConversationMessage;
import pe.edu.vallegrande.vgmsnotifications.domain.port.out.TenantScopeClientPort;
import pe.edu.vallegrande.vgmsnotifications.domain.port.out.InstitutionClientPort;
import pe.edu.vallegrande.vgmsnotifications.domain.vo.ListWindow;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import reactor.core.publisher.Flux;
import reactor.core.publisher.Mono;
import java.time.LocalDateTime;
import java.util.Comparator;
import java.util.UUID;

/**
 * Caso de uso del chat. Coordina el ciclo de vida de las conversaciones y delega la
 * creación ({@link ConversationCreation}), los mensajes ({@link ConversationMessages}) y
 * el acceso y la auditoría ({@link ConversationGuard}).
 */
@Service
public class ConversationService implements ManageConversationsUseCase {

    private static final Logger log = LoggerFactory.getLogger(ConversationService.class);

    /** Fijadas primero; después, la actividad más reciente. */
    private static final Comparator<Conversation> PINNED_THEN_RECENT = Comparator
            .comparing((Conversation conversation) -> !Boolean.TRUE.equals(conversation.getIsPinned()))
            .thenComparing(ConversationService::lastActivity, Comparator.reverseOrder());

    private final ConversationRepositoryPort conversationRepo;
    private final BusinessErrors failures;
    private final TenantScopeClientPort tenantScope;
    private final ConversationGuard guard;
    private final ConversationCreation creation;
    private final ConversationMessages messages;

    public ConversationService(ConversationRepositoryPort conversationRepo,
                               ConversationMessageRepositoryPort messageRepo,
                               UserClientPort users,
                               CallerClientPort identityProvider,
                               BusinessErrors failures, TenantScopeClientPort tenantScope,
                               InstitutionClientPort institutions) {
        this.conversationRepo = conversationRepo;
        this.failures = failures;
        this.tenantScope = tenantScope;
        this.guard = new ConversationGuard(conversationRepo, messageRepo, identityProvider, failures, log);
        this.creation = new ConversationCreation(conversationRepo, users, identityProvider, failures,
                tenantScope, institutions, guard, log);
        this.messages = new ConversationMessages(conversationRepo, messageRepo, users, failures, guard, log);
    }

    @Override
    @Transactional
    public Mono<Conversation> createConversation(String title, String type, UUID createdBy, UUID[] participants, String idempotencyKey) {
        return guard.auditMutation("CREATE_CONVERSATION", null,
                () -> creation.create(title, type, createdBy, participants, idempotencyKey));
    }

    @Override
    public Mono<Conversation> getConversation(UUID id, UUID actorUserId) {
        return guard.verifiedActor(actorUserId)
                .flatMap(actor -> guard.authorizedConversation(actor, id, false, false));
    }

    /** Interpreta el estado pedido en la capa de aplicación, también para llamantes que no son REST. */
    @Override
    public Flux<Conversation> listConversations(UUID userId, String deleted, ListWindow window) {
        // Se ordena (fijadas primero) antes de recortar: la ventana respeta el orden visible.
        return window.apply(Flux.defer(() -> listConversations(userId, deletedSelection(deleted))));
    }

    @Override
    public Flux<ConversationMessage> listMessages(UUID conversationId, UUID actorUserId, String deleted) {
        return Flux.defer(() -> listMessages(conversationId, actorUserId, deletedSelection(deleted)));
    }

    private boolean deletedSelection(String value) {
        if (!Boolean.TRUE.toString().equals(value) && !Boolean.FALSE.toString().equals(value)) {
            throw failures.invalid("Indique un estado de listado válido");
        }
        return Boolean.parseBoolean(value);
    }

    @Override
    public Flux<Conversation> listConversations(UUID userId, boolean deleted) {
        return deleted ? getDeletedConversations(userId) : getUserConversations(userId);
    }

    private Flux<Conversation> getUserConversations(UUID userId) {
        return guard.scopedActor()
                .flatMapMany(actor -> guard.requireOwnIdentity(actor.userId(), userId)
                        .thenMany(tenantScope.requireTenantId().flatMapMany(tenantId ->
                                conversationRepo.findByTenantIdAndParticipant(tenantId, actor.userId())
                                        .sort(PINNED_THEN_RECENT))));
    }

    private static LocalDateTime lastActivity(Conversation conversation) {
        return conversation.getLastMessageAt() != null ? conversation.getLastMessageAt() : conversation.getCreatedAt();
    }

    private Flux<Conversation> getDeletedConversations(UUID userId) {
        return guard.scopedActor().flatMapMany(actor ->
                guard.requireOwnIdentity(actor.userId(), userId)
                        .thenMany(tenantScope.requireTenantId().flatMapMany(tenant ->
                                conversationRepo.findDeletedByTenantIdAndParticipant(tenant, actor.userId())))
                        .filter(conversation -> guard.canManage(actor, conversation)));
    }

    @Override
    @Transactional
    public Mono<ConversationMessage> sendMessage(UUID conversationId, UUID senderUserId, String body) {
        return guard.auditMutation("SEND_MESSAGE", conversationId, () -> messages.send(conversationId, senderUserId, body));
    }

    @Override
    public Flux<ConversationMessage> listMessages(UUID conversationId, UUID actorUserId, boolean deleted) {
        return messages.list(conversationId, actorUserId, deleted);
    }

    @Override
    @Transactional
    public Mono<Void> markMessagesRead(UUID conversationId, UUID userId) {
        return guard.auditMutation("READ_MESSAGES", conversationId, () -> messages.markRead(conversationId, userId));
    }

    @Override
    @Transactional
    public Mono<ConversationMessage> editMessage(UUID conversationId, UUID messageId, String body) {
        return guard.auditMutation("EDIT_MESSAGE", messageId, () -> messages.edit(conversationId, messageId, body));
    }

    @Override
    @Transactional
    public Mono<Void> deleteMessage(UUID conversationId, UUID messageId, UUID actorUserId) {
        return guard.auditMutation("DELETE_MESSAGE", messageId, () -> messages.delete(conversationId, messageId, actorUserId));
    }

    @Override
    @Transactional
    public Mono<ConversationMessage> restoreMessage(UUID conversationId, UUID messageId, UUID actorUserId) {
        return guard.auditMutation("RESTORE_MESSAGE", messageId, () -> messages.restore(conversationId, messageId, actorUserId));
    }

    @Override
    @Transactional
    public Mono<Void> pinConversation(UUID conversationId, Boolean pinned, UUID actorUserId) {
        return guard.auditMutation("PIN_CONVERSATION", conversationId, () ->
                managedConversation(conversationId, actorUserId, false, (actor, conversation) -> {
                    LocalDateTime now = LocalDateTime.now(BUSINESS_ZONE);
                    conversation.pin(Boolean.TRUE.equals(pinned), now);
                    touch(conversation, actor, now);
                    return conversationRepo.save(conversation).then();
                }));
    }

    @Override
    @Transactional
    public Mono<Conversation> updateConversation(UUID id, String title, UUID actorUserId) {
        return guard.auditMutation("UPDATE_CONVERSATION", id, () -> !validTitle(title)
                ? Mono.error(failures.invalid("El título debe contener entre 1 y " + Conversation.MAX_TITLE_LENGTH + " caracteres"))
                : managedConversation(id, actorUserId, false, (actor, conversation) -> {
                    conversation.setTitle(title.trim());
                    touch(conversation, actor, LocalDateTime.now(BUSINESS_ZONE));
                    return conversationRepo.save(conversation);
                }));
    }

    @Override
    @Transactional
    public Mono<Void> deleteConversation(UUID id, UUID actorUserId) {
        return guard.auditMutation("DELETE_CONVERSATION", id, () ->
                managedConversation(id, actorUserId, true, (actor, conversation) -> guard.isDeleted(conversation)
                        ? Mono.<Void>empty()
                        : conversationRepo.setDeleted(id, actor.userId(), true)
                                .doOnSuccess(saved -> log.info("Conversación archivada id={} actor={} tenant={}",
                                        id, actor.userId(), conversation.getTenantId()))
                                .then()));
    }

    @Override
    @Transactional
    public Mono<Conversation> restoreConversation(UUID id, UUID actorUserId) {
        return guard.auditMutation("RESTORE_CONVERSATION", id, () ->
                managedConversation(id, actorUserId, true, (actor, conversation) -> guard.isDeleted(conversation)
                        ? conversationRepo.setDeleted(id, actor.userId(), false)
                                .doOnSuccess(saved -> log.info("Conversación restaurada id={} actor={} tenant={}",
                                        id, actor.userId(), conversation.getTenantId()))
                        : Mono.just(conversation)));
    }

    /** Conversación bloqueada que el actor verificado gestiona; luego aplica {@code change}. */
    private <T> Mono<T> managedConversation(UUID id, UUID actorUserId, boolean includeDeleted,
                                            java.util.function.BiFunction<Caller, Conversation, Mono<T>> change) {
        return guard.verifiedActor(actorUserId).flatMap(actor ->
                guard.authorizedConversation(actor, id, includeDeleted, true).flatMap(conversation ->
                        guard.requireManager(actor, conversation)
                                .then(Mono.defer(() -> change.apply(actor, conversation)))));
    }

    private static boolean validTitle(String title) {
        return title != null && !title.isBlank() && title.trim().length() <= Conversation.MAX_TITLE_LENGTH;
    }

    private static void touch(Conversation conversation, Caller actor, LocalDateTime now) {
        conversation.setUpdatedAt(now);
        conversation.setUpdatedBy(actor.userId().toString());
    }
}
