package pe.edu.vallegrande.vgmsnotifications.application.usecase.delivery;

import static pe.edu.vallegrande.vgmsnotifications.domain.model.NotificationDefaults.BUSINESS_ZONE;

import pe.edu.vallegrande.vgmsnotifications.domain.model.DeliveryStatus;
import pe.edu.vallegrande.vgmsnotifications.domain.port.out.NotificationHistoryRepositoryPort;
import pe.edu.vallegrande.vgmsnotifications.domain.port.out.NotificationInboxRepositoryPort;
import pe.edu.vallegrande.vgmsnotifications.domain.port.out.NotificationQueueRepositoryPort;
import pe.edu.vallegrande.vgmsnotifications.domain.port.out.UserClientPort;
import pe.edu.vallegrande.vgmsnotifications.domain.model.command.SendNotificationCommand;
import pe.edu.vallegrande.vgmsnotifications.domain.model.result.NotificationDeliveryResult;
import pe.edu.vallegrande.vgmsnotifications.domain.model.NotificationHistory;
import pe.edu.vallegrande.vgmsnotifications.domain.model.NotificationInbox;
import pe.edu.vallegrande.vgmsnotifications.domain.model.BusinessErrors;
import pe.edu.vallegrande.vgmsnotifications.domain.port.out.NotificationMetricsClientPort;
import pe.edu.vallegrande.vgmsnotifications.domain.model.NotificationQueue;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import reactor.core.publisher.Mono;
import java.time.LocalDateTime;
import java.util.UUID;

@Service
public class NotificationDeliveryService {
    private static final Logger log = LoggerFactory.getLogger(NotificationDeliveryService.class);
    private final NotificationInboxRepositoryPort inboxRepo;
    private final NotificationHistoryRepositoryPort historyRepo;
    private final NotificationQueueRepositoryPort queueRepo;
    private final UserClientPort userServiceClient;
    private final NotificationMetricsClientPort metrics;
    private final BusinessErrors failures;
    private final NotificationConversationDelivery conversations;
    public NotificationDeliveryService(NotificationInboxRepositoryPort inboxRepo,
            NotificationHistoryRepositoryPort historyRepo, NotificationQueueRepositoryPort queueRepo,
            UserClientPort userServiceClient, NotificationMetricsClientPort metrics, BusinessErrors failures,
            NotificationConversationDelivery conversations) {
        this.inboxRepo = inboxRepo;
        this.historyRepo = historyRepo;
        this.queueRepo = queueRepo;
        this.userServiceClient = userServiceClient;
        this.metrics = metrics;
        this.failures = failures;
        this.conversations = conversations;
    }
    private Mono<Void> validateStudentRecipient(SendNotificationCommand request, UUID tenantId) {
        return userServiceClient.getUserForAuthorization(request.getRecipientId())
                .filter(recipient -> recipient.active() && tenantId.toString().equals(recipient.tenantId()))
                .switchIfEmpty(Mono.error(failures.notFound("Destinatario no disponible")))
                .then(Mono.defer(() -> {
                    if (request.getStudentId() == null) return Mono.empty();
                    return userServiceClient.getUserForAuthorization(request.getStudentId())
                            .filter(student -> student.active() && tenantId.toString().equals(student.tenantId()))
                            .switchIfEmpty(Mono.error(failures.notFound("Estudiante no disponible")));
                }))
                .then(Mono.defer(() -> {
                    if (request.getStudentId() == null
                            || request.getStudentId().equals(request.getRecipientId())) return Mono.empty();
                    return userServiceClient.getStudentGuardians(request.getStudentId())
                            .filter(guardians -> guardians.contains(request.getRecipientId()))
                            .switchIfEmpty(Mono.error(failures.forbidden(
                                    "El destinatario no está vinculado al estudiante")))
                            .then();
                }));
    }

    public Mono<NotificationDeliveryResult> deliver(SendNotificationCommand request, String channel, String priority, UUID tenantId) {
        return validateStudentRecipient(request, tenantId)
                .then(previousDelivery(request, tenantId))
                .switchIfEmpty(Mono.defer(() -> deliverNew(request, channel, priority, tenantId)));
    }

    /**
     * Toma el candado de la clave antes de leer o crear proyecciones; la transacción lo
     * mantiene hasta guardar bandeja, historial y cola juntos.
     */
    private Mono<NotificationDeliveryResult> previousDelivery(SendNotificationCommand request, UUID tenantId) {
        String key = request.getIdempotencyKey();
        if (key == null) return Mono.empty();
        return inboxRepo.lockDeliveryKey(tenantId, "send:" + key)
                .then(Mono.defer(() -> inboxRepo.findByIdempotencyKey(key)))
                .flatMap(existing -> request.getRecipientId().equals(existing.getRecipientUserId())
                        && request.getSenderUserId().equals(existing.getSenderUserId())
                        ? Mono.just(new NotificationDeliveryResult(existing.getId(), DeliveryStatus.SENT.name(),
                                "Notificación ya procesada (duplicado)"))
                        : Mono.error(failures.conflict("La clave de envío pertenece a otro destinatario")));
    }

    private Mono<NotificationDeliveryResult> deliverNew(SendNotificationCommand request, String channel,
            String priority, UUID tenantId) {
        String title = normalizeTitle(request);
        return conversations.resolveOrCreateConversation(request.getSenderUserId(), request.getRecipientId(), tenantId, title)
                .flatMap(conversationId -> inboxRepo.save(createInbox(request, channel, priority, tenantId, conversationId, title)))
                .flatMap(savedInbox -> recordProjections(savedInbox, request, channel, priority, tenantId, title)
                        .doOnSuccess(ignored -> {
                            metrics.recordSent();
                            log.info("Notificación enviada: {} canal={} tipo={}",
                                    savedInbox.getId(), channel, request.getNotificationType());
                        })
                        .doOnError(error -> {
                            metrics.recordError();
                            log.error("No se pudo persistir la notificación {} errorType={}",
                                    savedInbox.getId(), error.getClass().getSimpleName());
                        })
                        .thenReturn(new NotificationDeliveryResult(savedInbox.getId(), DeliveryStatus.SENT.name(),
                                "Notificación enviada correctamente")));
    }

    /** Historial y cola representan la misma notificación: el historial usa el id de la bandeja. */
    private Mono<Void> recordProjections(NotificationInbox savedInbox, SendNotificationCommand request, String channel,
            String priority, UUID tenantId, String title) {
        NotificationHistory history = createHistory(request, channel, tenantId, title);
        history.setId(savedInbox.getId());
        return queueIdForLegacyChannel(channel, request, priority, tenantId)
                .map(java.util.Optional::of)
                .defaultIfEmpty(java.util.Optional.empty())
                .flatMap(queueId -> {
                    history.setQueueId(queueId.orElse(null));
                    return historyRepo.save(history);
                })
                .then(conversations.recordConversationMessage(request, savedInbox.getConversationId()));
    }

    private static String normalizeTitle(SendNotificationCommand request) {
        if (request.getTitle() != null && !request.getTitle().isBlank()) {
            return request.getTitle().trim();
        }
        return request.getNotificationType();
    }

    private Mono<UUID> queueIdForLegacyChannel(String channel, SendNotificationCommand request, String priority, UUID tenantId) {
        if (!pe.edu.vallegrande.vgmsnotifications.domain.vo.NotificationChannel.reachesExternal(channel)) {
            return Mono.empty();
        }
        NotificationQueue queue = new NotificationQueue(
                request.getRecipientId(), channel, request.getNotificationType(),
                priority, normalizeTitle(request), request.getMessage());
        // La sede viaja con la cola para que los reintentos conserven el tenant
        // y el historial de la cola pueda filtrarse por sede.
        queue.setTenantId(tenantId);
        return queueRepo.save(queue).map(NotificationQueue::getId);
    }
    private NotificationInbox createInbox(SendNotificationCommand request, String channel, String priority,
            UUID tenantId, UUID conversationId, String title) {
        NotificationInbox inbox = NotificationInbox.create(request.getRecipientId(), tenantId, LocalDateTime.now(BUSINESS_ZONE));
        inbox.setSenderUserId(request.getSenderUserId());
        inbox.setStudentId(request.getStudentId());
        inbox.setNotificationType(request.getNotificationType());
        inbox.setConversationId(conversationId);
        inbox.setIdempotencyKey(request.getIdempotencyKey());
        inbox.setTitle(title);
        inbox.setBody(request.getMessage());
        inbox.setChannel(channel);
        inbox.setCategory(request.getNotificationType());
        inbox.setPriority(priority);
        return inbox;
    }
    private NotificationHistory createHistory(SendNotificationCommand request, String channel, UUID tenantId, String title) {
        NotificationHistory history = new NotificationHistory();
        history.setRecipientId(request.getRecipientId());
        // The sender comes from the authenticated caller.
        history.setSenderUserId(request.getSenderUserId());
        history.setChannel(channel);
        history.setNotificationType(request.getNotificationType());
        history.setTitle(title);
        history.setBody(request.getMessage());
        history.setTenantId(tenantId);
        history.markSent(LocalDateTime.now(BUSINESS_ZONE));
        return history;
    }
    public Mono<UUID> resolveRecipientTenant(UUID recipientId) {
        return userServiceClient.getUser(recipientId).map(user -> user.institutionId()
                .orElseThrow(() -> failures.forbidden("El destinatario no tiene una sede válida")));
    }
}
