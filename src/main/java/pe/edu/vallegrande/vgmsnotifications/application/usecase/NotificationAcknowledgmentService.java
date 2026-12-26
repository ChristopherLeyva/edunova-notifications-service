package pe.edu.vallegrande.vgmsnotifications.application.usecase;

import pe.edu.vallegrande.vgmsnotifications.application.usecase.audit.MutationAudit;
import static pe.edu.vallegrande.vgmsnotifications.domain.model.NotificationDefaults.BUSINESS_ZONE;

import pe.edu.vallegrande.vgmsnotifications.domain.model.UserRole;
import pe.edu.vallegrande.vgmsnotifications.domain.port.in.AcknowledgeNotificationUseCase;
import pe.edu.vallegrande.vgmsnotifications.domain.port.out.NotificationInboxRepositoryPort;
import pe.edu.vallegrande.vgmsnotifications.domain.port.out.NotificationResponseRepositoryPort;
import pe.edu.vallegrande.vgmsnotifications.domain.model.NotificationReply;
import pe.edu.vallegrande.vgmsnotifications.domain.model.NotificationInbox;
import pe.edu.vallegrande.vgmsnotifications.domain.model.BusinessErrors;
import pe.edu.vallegrande.vgmsnotifications.domain.port.out.CallerClientPort;
import pe.edu.vallegrande.vgmsnotifications.domain.port.out.TenantScopeClientPort;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import reactor.core.publisher.Flux;
import reactor.core.publisher.Mono;
import java.time.LocalDateTime;
import java.util.UUID;

@Service
public class NotificationAcknowledgmentService implements AcknowledgeNotificationUseCase {

    private static final Logger log = LoggerFactory.getLogger(NotificationAcknowledgmentService.class);

    private final NotificationInboxRepositoryPort inboxRepo;
    private final NotificationResponseRepositoryPort responseRepo;
    private final BusinessErrors failures;
    private final CallerClientPort caller;
    private final TenantScopeClientPort tenantScope;

    public NotificationAcknowledgmentService(NotificationInboxRepositoryPort inboxRepo,
                                  NotificationResponseRepositoryPort responseRepo, BusinessErrors failures,
                                  CallerClientPort caller, TenantScopeClientPort tenantScope) {
        this.inboxRepo = inboxRepo;
        this.responseRepo = responseRepo;
        this.failures = failures;
        this.caller = caller;
        this.tenantScope = tenantScope;
    }

    @Override
    @Transactional
    public Mono<Void> acknowledge(UUID notificationId, UUID userId) {
        return MutationAudit.audited(log, "NOTIFICATION", "ACKNOWLEDGE", userId, notificationId, () -> {
            return tenantScope.requireTenantId()
                    .flatMap(tenantId -> inboxRepo.findById(notificationId)
                            .filter(inbox -> userId.equals(inbox.getRecipientUserId())
                                    && tenantId.equals(inbox.getTenantId()))
                            .switchIfEmpty(Mono.error(failures.notFound("Notificación no encontrada")))
                            .flatMap(inbox -> {
                                inbox.acknowledge(LocalDateTime.now(BUSINESS_ZONE));
                                return inboxRepo.save(inbox)
                                       .switchIfEmpty(Mono.error(failures.notFound("Notificación no encontrada")));
                            })
                            .flatMap(inbox -> {
                                NotificationReply response = new NotificationReply();
                                response.setNotificationId(notificationId);
                                response.setResponderUserId(userId);
                                response.setResponseType(pe.edu.vallegrande.vgmsnotifications.domain.model.NotificationResponseType.ACKNOWLEDGED.wireValue());
                                response.setTenantId(tenantId);
                                response.setCreatedAt(LocalDateTime.now(BUSINESS_ZONE));
                                return responseRepo.save(response);
                            })
                            .doOnSuccess(r -> log.info("Notificación {} confirmada", notificationId))
                            .then());
        });
    }

    @Override
    @Transactional
    public Mono<Void> respond(UUID notificationId, UUID userId, String responseType, String responseText) {
        return MutationAudit.audited(log, "NOTIFICATION", "RESPOND", userId, notificationId, () -> {
            String safeText = responseText == null ? "" : responseText.strip();
            if (safeText.length() > NotificationReply.MAX_RESPONSE_TEXT_LENGTH) {
                return Mono.error(new IllegalArgumentException("La respuesta no puede superar "
                        + NotificationReply.MAX_RESPONSE_TEXT_LENGTH + " caracteres"));
            }
            return tenantScope.requireTenantId()
                    .flatMap(tenantId -> inboxRepo.findById(notificationId)
                            .filter(inbox -> userId.equals(inbox.getRecipientUserId())
                                    && tenantId.equals(inbox.getTenantId()))
                            .switchIfEmpty(Mono.error(failures.notFound("Notificación no encontrada")))
                            .then(Mono.defer(() -> responseRepo.existsByTenantIdAndNotificationIdAndResponderUserId(
                                    tenantId, notificationId, userId)))
                            .flatMap(exists -> {
                                if (Boolean.TRUE.equals(exists)) {
                                    return Mono.error(failures.conflict("Ya respondiste a esta notificación"));
                                }
                                NotificationReply response = new NotificationReply();
                                response.setNotificationId(notificationId);
                                response.setResponderUserId(userId);
                                response.setResponseType(pe.edu.vallegrande.vgmsnotifications.domain.model.NotificationResponseType.parse(
                                        responseType, pe.edu.vallegrande.vgmsnotifications.domain.model.NotificationResponseType.QUESTION).wireValue());
                                response.setResponseText(safeText);
                                response.setTenantId(tenantId);
                                response.setCreatedAt(LocalDateTime.now(BUSINESS_ZONE));
                                return responseRepo.save(response)
                                       .switchIfEmpty(Mono.error(failures.conflict("Ya respondiste a esta notificación")));
                            })
                            .doOnSuccess(r -> log.info("Respuesta {} a notificación {}", responseType, notificationId))
                            .then());
        });
    }

    @Override
    public Mono<Boolean> isAcknowledged(UUID notificationId, UUID userId) {
        return tenantScope.requireTenantId().flatMap(tenantId -> inboxRepo.findById(notificationId)
                .filter(inbox -> userId.equals(inbox.getRecipientUserId()) && tenantId.equals(inbox.getTenantId()))
                .switchIfEmpty(Mono.error(failures.notFound("Notificación no encontrada")))
                .flatMap(inbox -> responseRepo.existsByTenantIdAndNotificationIdAndResponderUserId(tenantId, notificationId, userId)));
    }

    @Override
    public Flux<NotificationReply> getResponses(UUID notificationId, pe.edu.vallegrande.vgmsnotifications.domain.vo.ListWindow window) {
        return window.apply(authorizeManagerNotification(notificationId)
                .flatMapMany(inbox -> responseRepo.findByTenantIdAndNotificationId(inbox.getTenantId(), notificationId)));
    }

    @Override
    public Mono<Long> getResponseCount(UUID notificationId) {
        return authorizeManagerNotification(notificationId)
                .flatMap(inbox -> responseRepo.countByTenantIdAndNotificationId(inbox.getTenantId(), notificationId));
    }

    private Mono<NotificationInbox> authorizeManagerNotification(UUID notificationId) {
        return caller.resolveWithTenant().flatMap(actor -> {
            String role = actor.role() == null ? "" : actor.role().toUpperCase(java.util.Locale.ROOT);
            boolean admin = UserRole.ADMIN.matches(role);
            boolean manager = UserRole.parse(role).map(value -> java.util.EnumSet.of(UserRole.ADMIN, UserRole.DEVELOPER, UserRole.DIRECTOR, UserRole.COORDINATOR, UserRole.SECRETARY).contains(value)).orElse(false);
            if (!manager || (!admin && !actor.hasTenant())) {
                return Mono.error(failures.forbidden("Historial de respuestas restringido al personal gestor"));
            }
            return tenantScope.requireTenantId()
                    .flatMap(tenantId -> inboxRepo.findById(notificationId)
                            .filter(inbox -> tenantId.equals(inbox.getTenantId())
                                    && (admin || tenantId.toString().equals(actor.tenantId()))))
                    .switchIfEmpty(Mono.error(failures.notFound("Notificación no encontrada")));
        });
    }
}
