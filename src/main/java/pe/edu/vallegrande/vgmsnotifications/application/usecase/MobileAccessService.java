package pe.edu.vallegrande.vgmsnotifications.application.usecase;

import pe.edu.vallegrande.vgmsnotifications.application.usecase.audit.MutationAudit;
import pe.edu.vallegrande.vgmsnotifications.application.usecase.mobile.MobileAccessApproval;
import pe.edu.vallegrande.vgmsnotifications.application.usecase.mobile.MobileSessionIssuer;
import static pe.edu.vallegrande.vgmsnotifications.domain.model.NotificationDefaults.BUSINESS_ZONE;

import pe.edu.vallegrande.vgmsnotifications.domain.port.in.AuthenticateMobileUseCase;
import pe.edu.vallegrande.vgmsnotifications.domain.port.out.ConversationRepositoryPort;
import pe.edu.vallegrande.vgmsnotifications.domain.port.out.MobileCredentialsClientPort;
import pe.edu.vallegrande.vgmsnotifications.domain.port.out.UserClientPort;
import pe.edu.vallegrande.vgmsnotifications.domain.port.out.MobileAccessRequestRepositoryPort;
import pe.edu.vallegrande.vgmsnotifications.domain.port.out.MobileDeviceRepositoryPort;
import pe.edu.vallegrande.vgmsnotifications.domain.port.out.MobileSessionRepositoryPort;
import pe.edu.vallegrande.vgmsnotifications.domain.model.BusinessErrors;
import pe.edu.vallegrande.vgmsnotifications.domain.model.MobileAccess;
import pe.edu.vallegrande.vgmsnotifications.domain.model.result.MobileSessionTokens;
import pe.edu.vallegrande.vgmsnotifications.domain.model.MobileDevice;
import pe.edu.vallegrande.vgmsnotifications.domain.model.MobileSession;
import pe.edu.vallegrande.vgmsnotifications.domain.vo.ListWindow;
import pe.edu.vallegrande.vgmsnotifications.domain.vo.UserProfile;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import reactor.core.publisher.Flux;
import reactor.core.publisher.Mono;

import java.time.LocalDateTime;
import java.util.UUID;

/**
 * Acceso móvil de apoderados. Coordina la solicitud y el ingreso; delega la decisión
 * del aprobador ({@link MobileAccessApproval}) y las credenciales de sesión
 * ({@link MobileSessionIssuer}).
 */
@Service
public class MobileAccessService implements AuthenticateMobileUseCase {

    private static final Logger log = LoggerFactory.getLogger(MobileAccessService.class);
    private static final String NOT_A_PARENT = "No registrado como apoderado";
    private static final String UNAVAILABLE = pe.edu.vallegrande.vgmsnotifications.domain.model.MobileAccess.UNAVAILABLE_MESSAGE;

    private final MobileAccessRequestRepositoryPort accessRequestRepo;
    private final MobileDeviceRepositoryPort deviceRepo;
    private final MobileSessionRepositoryPort sessionRepo;
    private final UserClientPort userServiceClient;
    private final MobileCredentialsClientPort credentials;
    private final BusinessErrors failures;
    private final MobileAccessApproval approval;
    private final MobileSessionIssuer sessions;

    public MobileAccessService(
            MobileAccessRequestRepositoryPort accessRequestRepo,
            MobileDeviceRepositoryPort deviceRepo,
            MobileSessionRepositoryPort sessionRepo,
            UserClientPort userServiceClient,
            ConversationRepositoryPort conversationRepo,
            MobileCredentialsClientPort credentials,
            BusinessErrors failures) {
        this.accessRequestRepo = accessRequestRepo;
        this.deviceRepo = deviceRepo;
        this.sessionRepo = sessionRepo;
        this.userServiceClient = userServiceClient;
        this.credentials = credentials;
        this.failures = failures;
        this.approval = new MobileAccessApproval(accessRequestRepo, userServiceClient, conversationRepo, failures, log);
        this.sessions = new MobileSessionIssuer(deviceRepo, sessionRepo, credentials, failures, log);
    }

    @Override
    @Transactional
    public Mono<MobileAccess> requestAccess(
            String phoneNumber, String nationalId, String deviceName, String deviceId, String platform) {
        return verifiedParent(nationalId, phoneNumber)
                .switchIfEmpty(Mono.error(failures.accessRequest(NOT_A_PARENT)))
                .flatMap(verified -> {
                    UserProfile user = verified.profile();
                    MobileAccess request = newRequest(user, verified.phone(), verified.nationalId(), deviceName, deviceId, platform);
                    return accessRequestRepo.expirePendingByDeviceId(deviceId)
                            .then(accessRequestRepo.save(request))
                            .map(this::withProof)
                            .doOnSuccess(saved -> log.info("Solicitud de acceso creada request={} expira en {} min",
                                    saved == null ? null : saved.getId(), credentials.accessExpMinutes()));
                });
    }

    private record VerifiedParent(UserProfile profile, String nationalId, String phone) { }

    private static boolean isActiveParent(UserProfile user) {
        return user.id() != null && user.active() && user.institutionId().isPresent();
    }

    /**
     * Apoderado verificado por DNI y celular. Con el modo de demostración activo, unos datos
     * no registrados se asignan al apoderado de demostración; la solicitud guarda los datos de
     * ese apoderado para que la aprobación los vuelva a verificar.
     */
    private Mono<VerifiedParent> verifiedParent(String nationalId, String phoneNumber) {
        Mono<VerifiedParent> registered = userServiceClient.verifyParent(nationalId, phoneNumber)
                .filter(MobileAccessService::isActiveParent)
                .map(user -> new VerifiedParent(user, nationalId, phoneNumber));
        return credentials.demoParentAccess()
                .map(demo -> registered.onErrorResume(error -> Mono.empty())
                        .switchIfEmpty(Mono.defer(() -> userServiceClient.verifyParent(demo.nationalId(), demo.phone())
                                .filter(MobileAccessService::isActiveParent)
                                .doOnNext(user -> log.warn("Modo demostración: solicitud asignada al apoderado de demostración"))
                                .map(user -> new VerifiedParent(user, demo.nationalId(), demo.phone())))))
                .orElse(registered);
    }

    private MobileAccess newRequest(UserProfile user, String phoneNumber, String nationalId,
                                    String deviceName, String deviceId, String platform) {
        LocalDateTime expiresAt = LocalDateTime.now(BUSINESS_ZONE).plusMinutes(credentials.accessExpMinutes());
        MobileAccess request = new MobileAccess(user.id(), nationalId, phoneNumber, user.firstName(), user.lastName(),
                deviceId, deviceName, platform, expiresAt);
        request.setInstitutionId(user.institutionId().orElseThrow());
        return request;
    }

    /** La prueba firmada permite al dispositivo consultar e ingresar sin exponer la solicitud. */
    private MobileAccess withProof(MobileAccess saved) {
        saved.setRequestProof(credentials.issueProof(saved.getId(), saved.getUserId(), saved.getDeviceId()));
        return saved;
    }

    @Override
    @Transactional
    public Mono<MobileAccess> getAccessStatus(UUID requestId, String requestProof) {
        return verifiedRequest(requestId, requestProof)
                .map(request -> {
                    if (request.getId() == null || request.isExpired()) {
                        request.markExpired();
                    }
                    return request;
                });
    }

    @Override
    @Transactional
    public Mono<MobileSessionTokens> enterAccess(UUID requestId, String requestProof) {
        return verifiedRequest(requestId, requestProof)
                .filter(request -> MobileAccess.STATUS_APPROVED.equals(request.getStatus()) && !request.isExpired())
                .flatMap(request -> accessRequestRepo.consumeApproved(requestId)
                        .filter(Boolean::booleanValue).map(consumed -> request))
                .switchIfEmpty(Mono.error(failures.accessRequest(UNAVAILABLE)))
                .flatMap(request -> sessions.registerDevice(request.getUserId(), request.getDeviceName(),
                                request.getDeviceId(), request.getPlatform())
                        .flatMap(device -> sessions.open(request.getUserId(), device)));
    }

    private Mono<MobileAccess> verifiedRequest(UUID requestId, String proof) {
        return Mono.defer(() -> accessRequestRepo.findById(requestId))
                .filter(request -> credentials.matchesProof(proof, request.getId(), request.getUserId(), request.getDeviceId()))
                .switchIfEmpty(Mono.error(failures.accessRequest(UNAVAILABLE)));
    }

    @Override
    public Flux<MobileAccess> listAccessRequests(String status, UUID institutionScope, ListWindow window) {
        String effective = (status == null || status.isBlank())
                ? MobileAccess.STATUS_PENDING
                : status.toUpperCase();
        Flux<MobileAccess> requests = institutionScope == null
                ? accessRequestRepo.findByStatus(effective)
                : accessRequestRepo.findByStatusAndInstitution(effective, institutionScope);
        return window.apply(requests);
    }

    @Override
    @Transactional
    public Mono<MobileAccess> approveAccessRequest(UUID requestId, UUID adminUserId, UUID institutionScope) {
        return MutationAudit.audited(log, "ACCESS_REQUEST", "APPROVE_ACCESS_REQUEST", adminUserId,
                scopeLabel(institutionScope), requestId, () -> approval.approve(requestId, adminUserId, institutionScope));
    }

    @Override
    @Transactional
    public Mono<MobileAccess> rejectAccessRequest(UUID requestId, UUID adminUserId, UUID institutionScope) {
        return MutationAudit.audited(log, "ACCESS_REQUEST", "REJECT_ACCESS_REQUEST", adminUserId,
                scopeLabel(institutionScope), requestId, () -> approval.reject(requestId, adminUserId, institutionScope));
    }

    private static Object scopeLabel(UUID institutionScope) {
        return institutionScope == null ? "global" : institutionScope;
    }

    @Override
    @Transactional
    public Mono<MobileSessionTokens> loginAfterDeviceCheck(UUID userId, UUID deviceId, String deviceName, String deviceIdStr, String platform, String ipAddress) {
        return deviceRepo.findByIdAndUserId(deviceId, userId)
                .switchIfEmpty(Mono.error(failures.deviceNotRegistered("Dispositivo no registrado")))
                .flatMap(device -> {
                    device.markSeen(ipAddress);
                    return deviceRepo.save(device);
                })
                .flatMap(device -> sessions.open(userId, device));
    }

    @Override
    @Transactional
    public Mono<MobileSessionTokens> refreshToken(String refreshToken) {
        return sessionRepo.findByRefreshToken(refreshToken)
                .switchIfEmpty(Mono.error(failures.sessionExpired("Refresh token inválido")))
                .flatMap(session -> {
                    if (!session.isActive()) {
                        return Mono.error(failures.sessionExpired("Sesión ya cerrada"));
                    }
                    if (session.isExpired()) {
                        session.close();
                        return sessionRepo.save(session)
                                .then(Mono.error(failures.sessionExpired("Refresh token expirado")));
                    }
                    return sessions.rotate(session);
                });
    }

    @Override
    @Transactional
    public Mono<Void> logout(UUID sessionId, UUID userId) {
        return MutationAudit.audited(log, "ACCOUNT_GLOBAL", "LOGOUT", userId, sessionId,
                () -> closeOwnSession(sessionId, userId));
    }

    @Override
    public Flux<MobileSession> getActiveSessions(UUID userId) {
        return sessionRepo.findActiveByUserId(userId).filter(session -> !session.isExpired());
    }

    @Override
    @Transactional
    public Mono<Void> closeSession(UUID sessionId, UUID userId) {
        return MutationAudit.audited(log, "ACCOUNT_GLOBAL", "CLOSE_SESSION", userId, sessionId,
                () -> closeOwnSession(sessionId, userId));
    }

    private Mono<Void> closeOwnSession(UUID sessionId, UUID userId) {
        return sessionRepo.findByIdAndUserId(sessionId, userId)
                .switchIfEmpty(Mono.error(failures.sessionExpired("Sesión no encontrada")))
                .flatMap(session -> {
                    session.close();
                    return sessionRepo.save(session);
                })
                .then();
    }

    @Override
    public Flux<MobileDevice> getDevices(UUID userId) {
        return deviceRepo.findByUserId(userId);
    }

    @Override
    @Transactional
    public Mono<Void> updateDevice(UUID deviceId, UUID userId, String deviceName, Boolean trusted) {
        return MutationAudit.audited(log, "ACCOUNT_GLOBAL", "UPDATE_DEVICE", userId, deviceId, () ->
                ownDevice(deviceId, userId)
                        .flatMap(device -> {
                            if (deviceName != null) device.setDeviceName(deviceName);
                            if (trusted != null) device.setTrusted(trusted);
                            return deviceRepo.save(device);
                        })
                        .then());
    }

    @Override
    @Transactional
    public Mono<Void> removeDevice(UUID deviceId, UUID userId) {
        return MutationAudit.audited(log, "ACCOUNT_GLOBAL", "REMOVE_DEVICE", userId, deviceId, () ->
                ownDevice(deviceId, userId)
                        .flatMap(device -> sessionRepo.deactivateByDeviceIdAndUserId(deviceId, userId)
                                .then(deviceRepo.deleteByIdAndUserId(deviceId, userId))));
    }

    private Mono<MobileDevice> ownDevice(UUID deviceId, UUID userId) {
        return deviceRepo.findByIdAndUserId(deviceId, userId)
                .switchIfEmpty(Mono.error(failures.deviceNotRegistered("Dispositivo no encontrado")));
    }
}
