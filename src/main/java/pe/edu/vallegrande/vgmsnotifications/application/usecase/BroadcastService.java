package pe.edu.vallegrande.vgmsnotifications.application.usecase;

import pe.edu.vallegrande.vgmsnotifications.application.usecase.support.FailureChain;
import pe.edu.vallegrande.vgmsnotifications.application.usecase.delivery.BroadcastAudienceService;

import static pe.edu.vallegrande.vgmsnotifications.domain.model.NotificationDefaults.BUSINESS_ZONE;

import pe.edu.vallegrande.vgmsnotifications.domain.model.DeliveryStatus;
import pe.edu.vallegrande.vgmsnotifications.domain.model.BroadcastSegment;
import pe.edu.vallegrande.vgmsnotifications.domain.model.command.BroadcastDraft;
import pe.edu.vallegrande.vgmsnotifications.domain.vo.NotificationChannel;
import pe.edu.vallegrande.vgmsnotifications.domain.port.out.TenantScopeClientPort;

import pe.edu.vallegrande.vgmsnotifications.domain.port.in.SendBroadcastUseCase;
import pe.edu.vallegrande.vgmsnotifications.domain.port.out.CallerClientPort.Caller;
import pe.edu.vallegrande.vgmsnotifications.domain.port.out.BroadcastMessageRepositoryPort;
import pe.edu.vallegrande.vgmsnotifications.domain.port.out.NotificationHistoryRepositoryPort;
import pe.edu.vallegrande.vgmsnotifications.domain.port.out.NotificationInboxRepositoryPort;
import pe.edu.vallegrande.vgmsnotifications.domain.model.BroadcastMessage;
import pe.edu.vallegrande.vgmsnotifications.domain.model.BusinessErrors;
import pe.edu.vallegrande.vgmsnotifications.domain.model.NotificationHistory;
import pe.edu.vallegrande.vgmsnotifications.domain.model.NotificationInbox;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import org.springframework.transaction.ReactiveTransactionManager;
import org.springframework.transaction.reactive.TransactionalOperator;
import reactor.core.publisher.Flux;
import reactor.core.publisher.Mono;

import java.time.LocalDateTime;
import java.util.List;
import java.util.UUID;

@Service
public class BroadcastService implements SendBroadcastUseCase {

    private static final Logger log = LoggerFactory.getLogger(BroadcastService.class);

    private final NotificationInboxRepositoryPort inboxRepo;
    private final NotificationHistoryRepositoryPort historyRepo;
    private final BroadcastMessageRepositoryPort broadcastMsgRepo;
    private final TenantScopeClientPort tenantScope;
    private final BusinessErrors failures;
    private final TransactionalOperator transactions;

    private final BroadcastAudienceService audience;
    public BroadcastService(NotificationInboxRepositoryPort inboxRepo, NotificationHistoryRepositoryPort historyRepo,
            BroadcastMessageRepositoryPort broadcastMsgRepo, BroadcastAudienceService audience,
            TenantScopeClientPort tenantScope, BusinessErrors failures, ReactiveTransactionManager transactionManager) {
        this.inboxRepo = inboxRepo;
        this.historyRepo = historyRepo;
        this.broadcastMsgRepo = broadcastMsgRepo;
        this.audience = audience;
        this.tenantScope = tenantScope;
        this.failures = failures;
        this.transactions = TransactionalOperator.create(transactionManager);
    }

    @Override
    public Mono<BroadcastMessage> sendBroadcast(List<UUID> recipientIds, String notificationType, String title,
                                                String message, String priority, UUID requestedSenderId,
                                                String segmentType, Caller actor, String idempotencyKey,
                                                Integer gradeId, Integer sectionId) {
        return Mono.defer(() -> {
            requireOwnIdentity(requestedSenderId, actor);
            BroadcastDraft draft = BroadcastDraft.of(recipientIds, notificationType, title, message, priority, idempotencyKey);
            String segment = BroadcastSegment.parse(segmentType, BroadcastSegment.CUSTOM).name();
            return tenantScope.requireTenantId().flatMap(tenantId -> previousDelivery(tenantId, actor.userId(), idempotencyKey)
                    .switchIfEmpty(Mono.defer(() -> startAttempt(draft, actor, segment, gradeId, sectionId, tenantId))));
        });
    }

    private void requireOwnIdentity(UUID requestedSenderId, Caller actor) {
        if (requestedSenderId == null || !requestedSenderId.equals(actor.userId())) {
            throw failures.forbidden("Solo puedes enviar avisos con tu propia identidad");
        }
    }

    /**
     * Reintento con la misma clave: se devuelve el envío ya registrado sin crear un intento
     * nuevo ni entregar otra vez. Las carreras concurrentes las resuelve el bloqueo
     * transaccional de {@link #deliver}.
     */
    private Mono<BroadcastMessage> previousDelivery(UUID tenantId, UUID sender, String key) {
        return key == null ? Mono.empty() : broadcastMsgRepo.findByDeliveryKey(tenantId, sender, key);
    }

    private Mono<BroadcastMessage> startAttempt(BroadcastDraft draft, Caller actor, String segmentName,
            Integer gradeId, Integer sectionId, UUID tenantId) {
        BroadcastMessage attempt = BroadcastMessage.create(actor.userId(), actor.role(), segmentName,
                draft.notificationType(), draft.recipients().size(), tenantId, LocalDateTime.now(BUSINESS_ZONE));
        attempt.setGradeId(gradeId);
        attempt.setSectionId(sectionId);
        return broadcastMsgRepo.save(attempt).flatMap(saved -> transactions
                .execute(transaction -> deliver(saved, draft))
                .single()
                .flatMap(receipt -> java.util.Objects.equals(saved.getId(), receipt.getId())
                        ? Mono.just(receipt)
                        : closeAttempt(saved, DeliveryStatus.REPLAYED).thenReturn(receipt))
                .onErrorResume(error -> closeAttempt(saved, DeliveryStatus.FAILED)
                        .onErrorMap(auditFailure -> {
                            log.error("Broadcast outcome could not be recorded id={} errorType={}",
                                    saved.getId(), auditFailure.getClass().getSimpleName());
                            return FailureChain.withSecondary(error, auditFailure);
                        })
                        .then(Mono.error(error))));
    }

    private Mono<BroadcastMessage> deliver(BroadcastMessage attempt, BroadcastDraft draft) {
        UUID tenant = attempt.getTenantId();
        UUID sender = attempt.getSenderUserId();
        String key = draft.idempotencyKey();
        Mono<BroadcastMessage> previous = key == null ? Mono.empty()
                : inboxRepo.lockDeliveryKey(tenant, "broadcast:" + sender + ":" + key)
                        .then(Mono.defer(() -> broadcastMsgRepo.findByDeliveryKey(tenant, sender, key)));
        return previous.switchIfEmpty(Mono.defer(() -> deliverToAudience(attempt, draft)));
    }

    private Mono<BroadcastMessage> deliverToAudience(BroadcastMessage attempt, BroadcastDraft draft) {
        List<UUID> recipients = draft.recipients();
        return audience.validateSegment(attempt, recipients)
                .then(Mono.defer(() -> audience.validateRecipients(recipients, attempt.getTenantId(), attempt.getSenderRole())))
                .thenMany(Flux.fromIterable(recipients).concatMap(recipient -> sendIndividual(recipient,
                        attempt.getNotificationType(), draft.title(), draft.message(), draft.priority(),
                        attempt.getSenderUserId(), attempt.getTenantId())))
                .then(Mono.defer(() -> {
                    attempt.markSent(draft.idempotencyKey(), LocalDateTime.now(BUSINESS_ZONE));
                    return broadcastMsgRepo.save(attempt);
                }));
    }

    private Mono<BroadcastMessage> closeAttempt(BroadcastMessage attempt, DeliveryStatus outcome) {
        attempt.closeAttempt(outcome);
        return broadcastMsgRepo.save(attempt);
    }

    private Mono<Void> sendIndividual(UUID recipientId, String notificationType, String title, String message,
                                         String priority, UUID senderUserId, UUID tenantId) {
        NotificationInbox inbox = NotificationInbox.create(recipientId, tenantId, LocalDateTime.now(BUSINESS_ZONE));
        inbox.setSenderUserId(senderUserId);
        inbox.setNotificationType(notificationType);
        inbox.setTitle(title);
        inbox.setBody(message);
        inbox.setChannel(NotificationChannel.WEB.code());
        inbox.setCategory(notificationType);
        inbox.setPriority(priority);

        NotificationHistory history = new NotificationHistory();
        history.setRecipientId(recipientId);
        history.setSenderUserId(senderUserId);
        history.setChannel(NotificationChannel.WEB.code());
        history.setNotificationType(notificationType);
        history.setTitle(title);
        history.setBody(message);
        history.setTenantId(tenantId);
        history.markSent(LocalDateTime.now(BUSINESS_ZONE));

        return inboxRepo.save(inbox)
                .flatMap(saved -> {
                    history.setId(saved.getId());
                    return historyRepo.save(history);
                })
                .then();
    }

    /** Título legible del comunicado; sin él, la bandeja muestra el tipo. */
    static String normalizeTitle(String title, String notificationType) {
        return BroadcastDraft.normalizeTitle(title, notificationType);
    }

    @Override
    public Mono<List<UUID>> getRecipients(String segmentType, Integer gradeId, Integer sectionId) {
        return audience.getRecipients(segmentType, gradeId, sectionId);
    }
}
