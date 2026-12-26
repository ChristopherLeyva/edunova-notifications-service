package pe.edu.vallegrande.vgmsnotifications.application.usecase;

import pe.edu.vallegrande.vgmsnotifications.domain.vo.AuditOutcome;
import pe.edu.vallegrande.vgmsnotifications.application.usecase.delivery.NotificationDeliveryService;

import pe.edu.vallegrande.vgmsnotifications.domain.model.UserRole;
import pe.edu.vallegrande.vgmsnotifications.domain.port.out.TenantScopeClientPort;

import pe.edu.vallegrande.vgmsnotifications.domain.port.out.NotificationHistoryRepositoryPort;
import pe.edu.vallegrande.vgmsnotifications.domain.port.in.SendNotificationUseCase;
import pe.edu.vallegrande.vgmsnotifications.domain.model.result.NotificationHistoryResult;
import pe.edu.vallegrande.vgmsnotifications.domain.model.result.PageResult;
import pe.edu.vallegrande.vgmsnotifications.domain.model.command.SendNotificationCommand;
import pe.edu.vallegrande.vgmsnotifications.domain.model.result.NotificationDeliveryResult;
import pe.edu.vallegrande.vgmsnotifications.domain.model.NotificationHistory;
import pe.edu.vallegrande.vgmsnotifications.domain.model.BusinessErrors;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import pe.edu.vallegrande.vgmsnotifications.domain.port.out.CallerClientPort;
import java.util.concurrent.atomic.AtomicReference;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import reactor.core.publisher.Flux;
import reactor.core.publisher.Mono;

import java.util.UUID;
import pe.edu.vallegrande.vgmsnotifications.domain.port.out.CallerClientPort.Caller;
import pe.edu.vallegrande.vgmsnotifications.domain.vo.NotificationChannel;
import pe.edu.vallegrande.vgmsnotifications.domain.vo.NotificationPriority;

@Service
public class NotificationService implements SendNotificationUseCase {

    private static final java.util.Set<UserRole> SENDER_ROLES = java.util.EnumSet.of(UserRole.ADMIN, UserRole.DIRECTOR,
            UserRole.COORDINATOR, UserRole.SECRETARY, UserRole.DEVELOPER, UserRole.TEACHER, UserRole.GATEWAY);

    private static final Logger log = LoggerFactory.getLogger(NotificationService.class);

    private final NotificationHistoryRepositoryPort historyRepo;
    private final BusinessErrors failures;
    private final TenantScopeClientPort tenantScope;
    private final CallerClientPort caller;

    private final NotificationDeliveryService delivery;
    public NotificationService(NotificationDeliveryService delivery, NotificationHistoryRepositoryPort historyRepo,
            BusinessErrors failures, TenantScopeClientPort tenantScope, CallerClientPort caller) {
        this.delivery = delivery;
        this.historyRepo = historyRepo;
        this.failures = failures;
        this.tenantScope = tenantScope;
        this.caller = caller;
    }

    @Override
    @Transactional
    public Mono<NotificationDeliveryResult> send(SendNotificationCommand request) {
        return Mono.defer(() -> caller.requireAuthenticated().flatMap(actor -> {
            var auditTenant = new AtomicReference<UUID>();
            var notificationId = new AtomicReference<UUID>();
            var outcome = new AtomicReference<>(AuditOutcome.CANCELLED);
            return Mono.defer(() -> deliverAs(actor, authenticatedCopy(actor, request), auditTenant))
                    .doOnNext(result -> {
                        notificationId.set(result.getNotificationId());
                        outcome.set(AuditOutcome.SUCCESS);
                    })
                    .doOnError(error -> outcome.set(AuditOutcome.FAILED))
                    .doOnCancel(() -> outcome.set(AuditOutcome.CANCELLED))
                    .doFinally(signal -> log.info(
                            "Notification audit action=SEND actor={} role={} tenant={} notification={} recipient={} outcome={}",
                            actor.userId(), actor.role(), auditTenant.get(), notificationId.get(),
                            request == null ? null : request.getRecipientId(), outcome.get()));
        }));
    }

    /**
     * Valida remitente y contenido y devuelve una copia con la identidad verificada:
     * reintentos y suscripciones concurrentes no deben mutar la entrada del llamante.
     */
    private SendNotificationCommand authenticatedCopy(Caller actor, SendNotificationCommand request) {
        if (actor.userId() == null) throw failures.forbidden("Se requiere una identidad verificable");
        if (UserRole.parse(actor.role()).filter(SENDER_ROLES::contains).isEmpty()) {
            throw failures.forbidden("Se requiere un gestor autorizado");
        }
        if (request == null) throw failures.invalid("Indique los datos del envío");
        request.validate();
        if (request.getSenderUserId() != null && !actor.userId().equals(request.getSenderUserId())) {
            throw failures.forbidden("Solo puedes enviar avisos con tu propia identidad");
        }
        String channel = request.getChannel() == null ? NotificationChannel.WEB.code() : request.getChannel();
        return new SendNotificationCommand(request.getRecipientId(), request.getStudentId(),
                request.getNotificationType(), request.getMessage(), channel,
                NotificationPriority.normalize(request.getPriority()),
                request.getTitle(), actor.userId(), request.getIdempotencyKey());
    }

    private Mono<NotificationDeliveryResult> deliverAs(Caller actor, SendNotificationCommand command,
            AtomicReference<UUID> auditTenant) {
        return tenantScope.currentTenantId().flatMap(scope -> {
            auditTenant.set(scope.orElse(null));
            if (scope.isPresent()) return delivery.deliver(command, command.getChannel(), command.getPriority(), scope.get());
            if (!actor.isGlobalAdmin() && !UserRole.GATEWAY.matches(actor.role())) {
                return Mono.error(failures.forbidden("El remitente requiere una institución autenticada"));
            }
            return deliverToRecipientTenant(command, auditTenant);
        });
    }

    /** Solo un sistema verificado o la administración global resuelven una sede ausente. */
    private Mono<NotificationDeliveryResult> deliverToRecipientTenant(SendNotificationCommand command,
            AtomicReference<UUID> auditTenant) {
        return delivery.resolveRecipientTenant(command.getRecipientId()).flatMap(resolved -> {
            auditTenant.set(resolved);
            return resolved == null
                    ? Mono.<NotificationDeliveryResult>error(failures.forbidden("El destinatario no tiene una sede válida"))
                    : delivery.deliver(command, command.getChannel(), command.getPriority(), resolved)
                            .contextWrite(context -> context.put(TenantScopeClientPort.CONTEXT_KEY, resolved));
        }).switchIfEmpty(Mono.error(failures.forbidden("No se pudo resolver la sede del destinatario")));
    }

    @Override
    public Mono<PageResult<NotificationHistoryResult>> getHistory(UUID recipientId, int page, int size) {
        int offset = page * size;
        return tenantScope.requireTenantId().flatMap(tenantId -> historyRepo
                .findByTenantIdAndRecipientIdPaginated(tenantId, recipientId, offset, size)
                .collectList()
                .zipWith(historyRepo.countByTenantIdAndRecipientId(tenantId, recipientId))
                .map(tuple -> new PageResult<>(
                        tuple.getT1().stream().map(this::toHistoryResult).toList(),
                        page, size, tuple.getT2())));
    }

    @Override
    public Mono<PageResult<NotificationHistoryResult>> getAllHistory(int page, int size, UUID tenantId, String role) {
        return queryManagementHistory(page, size, tenantId, role);
    }

    public Mono<PageResult<NotificationHistoryResult>> getAllHistory(int page, int size, String role) {
        // Usar la institución verificada del contexto; Optional representa su ausencia.
        return tenantScope.currentTenantId()
                .flatMap(requestScope -> queryManagementHistory(page, size,
                        requestScope.orElse(null),
                        role));
    }

    private Mono<PageResult<NotificationHistoryResult>> queryManagementHistory(int page, int size, UUID tenantId, String role) {
        if (UserRole.parse(role).filter(value -> java.util.EnumSet.of(UserRole.ADMIN, UserRole.DIRECTOR,
                UserRole.COORDINATOR, UserRole.SECRETARY, UserRole.DEVELOPER).contains(value)).isEmpty()) {
            return Mono.error(failures.forbidden("Historial global restringido al personal gestor"));
        }
        int offset = page * size;
        // La lectura entre instituciones requiere el rol ADMIN explícito.
        boolean global = UserRole.ADMIN.matches(role);
        if (!global && tenantId == null) {
            log.warn("Rol {} pidio el historial global sin sede; se rechaza", role);
            return Mono.error(failures.invalid("El rol " + role + " no tiene sede asignada"));
        }
        Flux<NotificationHistory> query = global
                ? historyRepo.findAllTenantsForGlobalAdmin(offset, size)
                : historyRepo.findByTenantIdPaginated(tenantId, offset, size);
        Mono<Long> countPublisher = global
                ? historyRepo.countAllTenantsForGlobalAdmin()
                : historyRepo.countByTenantId(tenantId);
        return query.collectList()
                .zipWith(countPublisher)
                .map(tuple -> new PageResult<>(
                        tuple.getT1().stream().map(this::toHistoryResult).toList(),
                        page, size, tuple.getT2()));
    }

    private NotificationHistoryResult toHistoryResult(NotificationHistory h) {
        NotificationHistoryResult hr = new NotificationHistoryResult();
        hr.setId(h.getId());
        hr.setRecipientId(h.getRecipientId());
        hr.setSenderUserId(h.getSenderUserId());
        hr.setChannel(h.getChannel());
        hr.setNotificationType(h.getNotificationType());
        hr.setTitle(h.getTitle());
        hr.setBody(h.getBody());
        hr.setStatus(h.getStatus());
        hr.setChannelStatus(h.getChannelStatus());
        hr.setErrorMessage(h.getErrorMessage());
        hr.setSentAt(h.getSentAt());
        return hr;
    }

}
