package pe.edu.vallegrande.vgmsnotifications.application.usecase.mobile;

import static pe.edu.vallegrande.vgmsnotifications.domain.model.NotificationDefaults.BUSINESS_ZONE;

import java.time.LocalDateTime;
import java.util.List;
import java.util.UUID;
import org.slf4j.Logger;
import pe.edu.vallegrande.vgmsnotifications.domain.model.BusinessErrors;
import pe.edu.vallegrande.vgmsnotifications.domain.model.Conversation;
import pe.edu.vallegrande.vgmsnotifications.domain.model.MobileAccess;
import pe.edu.vallegrande.vgmsnotifications.domain.port.out.ConversationRepositoryPort;
import pe.edu.vallegrande.vgmsnotifications.domain.port.out.MobileAccessRequestRepositoryPort;
import pe.edu.vallegrande.vgmsnotifications.domain.port.out.UserClientPort;
import pe.edu.vallegrande.vgmsnotifications.domain.vo.UserProfile;
import reactor.core.publisher.Mono;

/**
 * Decisión sobre una solicitud de acceso móvil dentro del ámbito del aprobador:
 * ADMIN (ámbito nulo) ve todas; el director, solo las de su institución.
 */
public class MobileAccessApproval {

    private static final String NOT_A_PARENT = "No registrado como apoderado";

    private final MobileAccessRequestRepositoryPort accessRequestRepo;
    private final UserClientPort userServiceClient;
    private final ConversationRepositoryPort conversationRepo;
    private final BusinessErrors failures;
    private final Logger log;

    public MobileAccessApproval(MobileAccessRequestRepositoryPort accessRequestRepo, UserClientPort userServiceClient,
                                ConversationRepositoryPort conversationRepo, BusinessErrors failures, Logger log) {
        this.accessRequestRepo = accessRequestRepo;
        this.userServiceClient = userServiceClient;
        this.conversationRepo = conversationRepo;
        this.failures = failures;
        this.log = log;
    }

    public Mono<MobileAccess> approve(UUID requestId, UUID adminUserId, UUID institutionScope) {
        return scopedRequest(requestId, institutionScope)
                .flatMap(this::requirePending)
                .flatMap(request -> verifiedParent(request)
                        .flatMap(parent -> grant(request, parent, adminUserId, institutionScope)))
                .doOnSuccess(saved -> log.info("Solicitud aprobada request={}", requestId));
    }

    public Mono<MobileAccess> reject(UUID requestId, UUID adminUserId, UUID institutionScope) {
        return scopedRequest(requestId, institutionScope).flatMap(request -> {
            if (!MobileAccess.STATUS_PENDING.equals(request.getStatus())) {
                return Mono.error(failures.conflict("La solicitud ya fue procesada"));
            }
            request.reject(adminUserId);
            return accessRequestRepo.save(request)
                    .flatMap(saved -> accessRequestRepo.closeActiveSessionsByUserId(saved.getUserId()).thenReturn(saved))
                    .doOnSuccess(saved -> log.info("Solicitud rechazada request={}", requestId));
        });
    }

    /** Una solicitud pendiente vencida se marca expirada; una ya decidida no se vuelve a decidir. */
    private Mono<MobileAccess> requirePending(MobileAccess request) {
        if (MobileAccess.STATUS_PENDING.equals(request.getStatus()) && request.isExpired()) {
            request.markExpired();
            return accessRequestRepo.save(request).then(Mono.error(failures.conflict("La solicitud ha expirado")));
        }
        return MobileAccess.STATUS_PENDING.equals(request.getStatus())
                ? Mono.just(request) : Mono.error(failures.conflict("La solicitud ya fue procesada"));
    }

    /** El apoderado se vuelve a verificar al aprobar: pudo cambiar desde que pidió acceso. */
    private Mono<UserProfile> verifiedParent(MobileAccess request) {
        return userServiceClient.verifyParent(request.getNationalId(), request.getPhoneNumber())
                .filter(user -> user.id() != null && user.active() && user.institutionId().isPresent()
                        && user.id().equals(request.getUserId()))
                .switchIfEmpty(Mono.error(failures.conflict(NOT_A_PARENT)));
    }

    private Mono<MobileAccess> grant(MobileAccess request, UserProfile parent, UUID adminUserId, UUID institutionScope) {
        UUID parentInstitution = parent.institutionId().orElseThrow();
        if (institutionScope != null && !institutionScope.equals(parentInstitution)) {
            return Mono.error(requestNotFound());
        }
        request.setInstitutionId(parentInstitution);
        request.approve(adminUserId);
        return accessRequestRepo.save(request)
                .flatMap(saved -> ensureParentConversation(saved, parentInstitution, adminUserId).thenReturn(saved));
    }

    /**
     * Solicitud dentro del ámbito del aprobador. Inexistente o de otra sede se
     * responden igual (404 sin datos) para no revelar solicitudes ajenas.
     */
    private Mono<MobileAccess> scopedRequest(UUID requestId, UUID institutionScope) {
        return accessRequestRepo.findById(requestId)
                .filter(request -> institutionScope == null || institutionScope.equals(request.getInstitutionId()))
                .switchIfEmpty(Mono.error(requestNotFound()));
    }

    private RuntimeException requestNotFound() {
        return failures.notFound("Solicitud no encontrada");
    }

    /**
     * Crea (o reutiliza) la conversación directa aprobador↔apoderado para que el chat aparezca
     * de inmediato en ambos lados. La sede es la del apoderado, que filtra su bandeja por ella.
     */
    private Mono<Void> ensureParentConversation(MobileAccess request, UUID tenantId, UUID adminUserId) {
        UUID parentUserId = request.getUserId();
        if (parentUserId == null || adminUserId == null || adminUserId.equals(parentUserId)) {
            return Mono.empty();
        }
        return conversationRepo.findDirectBetween(tenantId, adminUserId, parentUserId)
                .switchIfEmpty(Mono.defer(() -> conversationRepo.save(Conversation.create(conversationTitle(request),
                        Conversation.DEFAULT_TYPE, adminUserId, List.of(adminUserId, parentUserId), tenantId,
                        LocalDateTime.now(BUSINESS_ZONE)))))
                .doOnSuccess(conversation -> log.info("Conversación de aprobación lista conversation={} tenant={}",
                        conversation.getId(), tenantId))
                .then();
    }

    private static String conversationTitle(MobileAccess request) {
        String name = (nullToEmpty(request.getFirstName()) + " " + nullToEmpty(request.getLastName())).trim();
        return name.isEmpty() ? "Apoderado: DNI " + nullToEmpty(request.getNationalId()) : "Apoderado: " + name;
    }

    private static String nullToEmpty(String value) {
        return value == null ? "" : value;
    }
}
