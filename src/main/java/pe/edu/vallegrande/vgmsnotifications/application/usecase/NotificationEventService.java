package pe.edu.vallegrande.vgmsnotifications.application.usecase;

import pe.edu.vallegrande.vgmsnotifications.domain.vo.AuditOutcome;
import static pe.edu.vallegrande.vgmsnotifications.domain.model.NotificationDefaults.BUSINESS_ZONE;

import pe.edu.vallegrande.vgmsnotifications.domain.model.UserRole;
import pe.edu.vallegrande.vgmsnotifications.domain.model.NotificationLimits;
import pe.edu.vallegrande.vgmsnotifications.domain.model.NotificationQueue;
import pe.edu.vallegrande.vgmsnotifications.domain.vo.FailureReason;
import pe.edu.vallegrande.vgmsnotifications.domain.exception.BusinessException;
import pe.edu.vallegrande.vgmsnotifications.domain.port.in.ProcessNotificationEventUseCase;
import pe.edu.vallegrande.vgmsnotifications.domain.port.out.EventPayloadClientPort;
import pe.edu.vallegrande.vgmsnotifications.domain.port.out.NotificationEventRepositoryPort;
import pe.edu.vallegrande.vgmsnotifications.domain.model.NotificationEvent;
import pe.edu.vallegrande.vgmsnotifications.domain.port.out.TenantScopeClientPort;
import pe.edu.vallegrande.vgmsnotifications.domain.port.out.CallerClientPort;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import reactor.core.publisher.Flux;
import reactor.core.publisher.Mono;
import java.time.LocalDateTime;
import java.util.Map;
import pe.edu.vallegrande.vgmsnotifications.domain.model.command.EventPayload;
import java.util.UUID;

@Service
public class NotificationEventService implements ProcessNotificationEventUseCase {

    private static final int MAX_DELIVERY_ATTEMPTS = NotificationQueue.DEFAULT_MAX_RETRIES;
    private static final int BYTES_PER_KB = 1024;
    private static final int MAX_PAYLOAD_BYTES = 64 * BYTES_PER_KB;
    private static final java.util.regex.Pattern EVENT_TYPE = java.util.regex.Pattern.compile(
            NotificationLimits.TYPE_IDENTIFIER_PATTERN);
    private static final java.util.regex.Pattern SOURCE_SERVICE = java.util.regex.Pattern.compile(
            NotificationLimits.SOURCE_SERVICE_PATTERN);

    private static final Logger log = LoggerFactory.getLogger(NotificationEventService.class);

    private final NotificationEventRepositoryPort eventRepo;
    private final EventPayloadClientPort payloadSerializer;
    private final TenantScopeClientPort tenantScope;
    private final CallerClientPort caller;
    private final pe.edu.vallegrande.vgmsnotifications.domain.port.out.EventPublisherClientPort publisher;

    public NotificationEventService(NotificationEventRepositoryPort eventRepo,
            EventPayloadClientPort payloadSerializer, TenantScopeClientPort tenantScope, CallerClientPort caller,
            pe.edu.vallegrande.vgmsnotifications.domain.port.out.EventPublisherClientPort publisher) {
        this.eventRepo = eventRepo;
        this.payloadSerializer = payloadSerializer;
        this.tenantScope = tenantScope;
        this.caller = caller;
        this.publisher = publisher;
    }

    @Override
    @Transactional
    public Mono<Void> ingestEvent(String eventType, String sourceService, EventPayload payload, String ingestionKey) {
        if (!validHeader(eventType, sourceService, payload, ingestionKey)) {
            return Mono.error(new BusinessException(FailureReason.INVALID_INPUT,
                    "Indique un tipo, origen y contenido de evento válidos"));
        }
        return tenantScope.requireTenantId().flatMap(tenantId -> Mono.defer(() -> {
            requirePayloadTenant(payload, tenantId);
            pe.edu.vallegrande.vgmsnotifications.domain.model.NotificationEventPayload.validate(eventType, sourceService, payload);
            NotificationEvent event = newEvent(eventType, sourceService, ingestionKey, tenantId);
            event.setPayload(serializedPayload(payload.toFields()));
            return publisher.requirePublisher(sourceService, tenantId).then(Mono.defer(() -> eventRepo.save(event)))
                    .doOnSuccess(saved -> log.info("Evento ingresado: {} desde {} (tenant={})", eventType, sourceService, tenantId))
                    .then();
        }));
    }

    private static boolean validHeader(String eventType, String sourceService, EventPayload payload, String ingestionKey) {
        return eventType != null && EVENT_TYPE.matcher(eventType).matches()
                && sourceService != null && SOURCE_SERVICE.matcher(sourceService).matches()
                && payload != null
                && (ingestionKey == null || NotificationLimits.isIdempotencyKey(ingestionKey));
    }

    /** Un payload que declara otra institución no puede colarse en la sede autenticada. */
    private static void requirePayloadTenant(EventPayload payload, UUID tenantId) {
        if (payload.declaredTenants().stream().anyMatch(declared -> !tenantId.equals(declared))) {
            throw new BusinessException(FailureReason.ACCESS_DENIED,
                    "El contenido del evento no corresponde a la institución autenticada");
        }
    }

    private static NotificationEvent newEvent(String eventType, String sourceService, String ingestionKey, UUID tenantId) {
        NotificationEvent event = new NotificationEvent();
        event.setIngestionKey(sourceService + ":" + (ingestionKey == null ? UUID.randomUUID() : ingestionKey));
        event.setEventType(eventType);
        event.setSourceService(sourceService);
        event.setTenantId(tenantId);
        event.enqueue(MAX_DELIVERY_ATTEMPTS, LocalDateTime.now(BUSINESS_ZONE));
        return event;
    }

    private String serializedPayload(Map<String, Object> payload) {
        String payloadJson = payloadSerializer.toJson(payload);
        if (payloadJson.getBytes(java.nio.charset.StandardCharsets.UTF_8).length > MAX_PAYLOAD_BYTES) {
            throw new BusinessException(FailureReason.INVALID_INPUT,
                    "Los datos del evento no pueden superar " + MAX_PAYLOAD_BYTES / BYTES_PER_KB + " KB");
        }
        return payloadJson;
    }

    @Override
    public Mono<Void> processEvent(NotificationEvent event) {
        return Mono.defer(() -> {
            var outcome = new java.util.concurrent.atomic.AtomicReference<>(AuditOutcome.CANCELLED);
            return Mono.defer(() -> {
                if (event == null || event.getId() == null || event.getTenantId() == null) {
                    return Mono.<Void>error(new BusinessException(FailureReason.INVALID_INPUT, "Indique un evento con identidad e institución"));
                }
                event.markProcessed(LocalDateTime.now(BUSINESS_ZONE));
                return eventRepo.save(event).then();
            }).doOnSuccess(ignored -> outcome.set(AuditOutcome.SUCCESS))
              .doOnError(error -> outcome.set(AuditOutcome.FAILED))
              .doOnCancel(() -> outcome.set(AuditOutcome.CANCELLED))
              .doFinally(signal -> log.info(
                    "Notification audit action=PROCESS_EVENT actor=notification-event-scheduler tenant={} event={} outcome={}",
                    event == null ? null : event.getTenantId(), event == null ? null : event.getId(), outcome.get()));
        });
    }

    @Override
    public Flux<NotificationEvent> listAuthorizedEvents(pe.edu.vallegrande.vgmsnotifications.domain.vo.ListWindow window) {
        return window.apply(listEventsInScope());
    }

    private Flux<NotificationEvent> listEventsInScope() {
        return caller.requireAuthenticated()
                .flatMapMany(actor -> {
                    if (actor.isGlobalAdmin()) {
                        log.info("Notification audit action=LIST_EVENTS actor={} role=ADMIN scope=ALL_TENANTS", actor.userId());
                        return eventRepo.findAllTenantsForGlobalAdmin();
                    }
                    if (!UserRole.parse(actor.role()).map(value -> java.util.EnumSet.of(UserRole.DIRECTOR, UserRole.COORDINATOR, UserRole.SECRETARY, UserRole.DEVELOPER).contains(value)).orElse(false)
                            || !actor.hasTenant()) {
                        return Flux.error(new BusinessException(FailureReason.ACCESS_DENIED, "Se requiere un gestor con sede"));
                    }
                    return eventRepo.findAllByTenantId(UUID.fromString(actor.tenantId()));
                });
    }

}
