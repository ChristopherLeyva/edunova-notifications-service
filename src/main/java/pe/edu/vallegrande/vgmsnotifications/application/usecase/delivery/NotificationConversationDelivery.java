package pe.edu.vallegrande.vgmsnotifications.application.usecase.delivery;

import pe.edu.vallegrande.vgmsnotifications.application.usecase.support.NotificationConversationNames;
import static pe.edu.vallegrande.vgmsnotifications.domain.model.NotificationDefaults.BUSINESS_ZONE;

import pe.edu.vallegrande.vgmsnotifications.domain.port.out.ConversationMessageRepositoryPort;
import pe.edu.vallegrande.vgmsnotifications.domain.port.out.ConversationRepositoryPort;
import pe.edu.vallegrande.vgmsnotifications.domain.port.out.UserClientPort;
import pe.edu.vallegrande.vgmsnotifications.domain.model.command.SendNotificationCommand;
import pe.edu.vallegrande.vgmsnotifications.domain.model.Conversation;
import pe.edu.vallegrande.vgmsnotifications.domain.model.ConversationMessage;
import pe.edu.vallegrande.vgmsnotifications.domain.vo.UserProfile;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import reactor.core.publisher.Mono;
import java.time.LocalDateTime;
import java.util.List;
import java.util.UUID;

@Service
public class NotificationConversationDelivery {
    private static final Logger log = LoggerFactory.getLogger(NotificationConversationDelivery.class);
    private final ConversationRepositoryPort conversationRepo;
    private final ConversationMessageRepositoryPort messageRepo;
    private final UserClientPort userServiceClient;
    public NotificationConversationDelivery(ConversationRepositoryPort conversationRepo,
            ConversationMessageRepositoryPort messageRepo, UserClientPort userServiceClient) {
        this.conversationRepo = conversationRepo;
        this.messageRepo = messageRepo;
        this.userServiceClient = userServiceClient;
    }
    public Mono<Void> recordConversationMessage(SendNotificationCommand request, UUID conversationId) {
        if (request.getSenderUserId() == null || conversationId == null) {
            return Mono.empty();
        }
        UUID senderId = request.getSenderUserId();
        return userServiceClient.getUser(senderId)
                .map(NotificationConversationDelivery::userDisplayName)
                .defaultIfEmpty("Colegio")
                // Solo el nombre visible degrada a "Colegio" si vg-ms-user no responde.
                .onErrorResume(NotificationConversationNames::isDependencyFailure, e -> {
                    log.warn("No se pudo resolver el nombre del remitente errorType={}", e.getClass().getSimpleName());
                    return Mono.just("Colegio");
                })
                .flatMap(senderName -> conversationRepo.findByIdForUpdate(conversationId)
                        .filter(conv -> Boolean.TRUE.equals(conv.getIsActive()) && conv.getDeletedAt() == null)
                        .flatMap(conv -> {
                            ConversationMessage message = ConversationMessage.create(conversationId, senderId, senderName,
                                    request.getMessage(), conv.getTenantId(), null, LocalDateTime.now(BUSINESS_ZONE));
                            return messageRepo.save(message).flatMap(saved ->
                                    conversationRepo.refreshMessageSummary(conversationId, senderId).thenReturn(saved));
                        }))
                .then()
                .doOnError(e -> {
                    log.warn("No se pudo escribir mensaje en conversación {} errorType={}", conversationId, e.getClass().getSimpleName());
                });
    }

    private static String userDisplayName(UserProfile user) {
        return user.displayName("Colegio");
    }

    public Mono<UUID> resolveOrCreateConversation(UUID senderId, UUID recipientId, UUID tenantId, String title) {
        Mono<Conversation> existing = tenantId != null
                ? conversationRepo.findDirectBetween(tenantId, senderId, recipientId)
                : conversationRepo.findDirectBetween(senderId, recipientId);

        return existing
                .switchIfEmpty(Mono.defer(() -> {
                    Conversation conv = Conversation.create(title, Conversation.DEFAULT_TYPE, senderId, List.of(senderId, recipientId), tenantId,
                            LocalDateTime.now(BUSINESS_ZONE));
                    return conversationRepo.save(conv);
                }))
                .map(Conversation::getId);
    }
}
