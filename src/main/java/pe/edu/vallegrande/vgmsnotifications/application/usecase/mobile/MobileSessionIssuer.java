package pe.edu.vallegrande.vgmsnotifications.application.usecase.mobile;

import static pe.edu.vallegrande.vgmsnotifications.domain.model.NotificationDefaults.BUSINESS_ZONE;

import java.time.Instant;
import java.time.LocalDateTime;
import java.util.UUID;
import org.slf4j.Logger;
import pe.edu.vallegrande.vgmsnotifications.application.usecase.audit.MutationAudit;
import pe.edu.vallegrande.vgmsnotifications.domain.model.BusinessErrors;
import pe.edu.vallegrande.vgmsnotifications.domain.model.MobileDevice;
import pe.edu.vallegrande.vgmsnotifications.domain.model.MobileSession;
import pe.edu.vallegrande.vgmsnotifications.domain.model.result.MobileSessionTokens;
import pe.edu.vallegrande.vgmsnotifications.domain.port.out.MobileCredentialsClientPort;
import pe.edu.vallegrande.vgmsnotifications.domain.port.out.MobileDeviceRepositoryPort;
import pe.edu.vallegrande.vgmsnotifications.domain.port.out.MobileSessionRepositoryPort;
import reactor.core.publisher.Mono;

/** Registro de dispositivos y emisión o rotación de las credenciales de una sesión móvil. */
public class MobileSessionIssuer {

    private static final long MILLIS_PER_SECOND = 1000;
    private static final String UNAVAILABLE = pe.edu.vallegrande.vgmsnotifications.domain.model.MobileAccess.UNAVAILABLE_MESSAGE;

    private final MobileDeviceRepositoryPort deviceRepo;
    private final MobileSessionRepositoryPort sessionRepo;
    private final MobileCredentialsClientPort credentials;
    private final BusinessErrors failures;
    private final Logger log;

    public MobileSessionIssuer(MobileDeviceRepositoryPort deviceRepo, MobileSessionRepositoryPort sessionRepo,
                               MobileCredentialsClientPort credentials, BusinessErrors failures, Logger log) {
        this.deviceRepo = deviceRepo;
        this.sessionRepo = sessionRepo;
        this.credentials = credentials;
        this.failures = failures;
        this.log = log;
    }

    /**
     * Alta atómica: dos ingresos simultáneos del mismo dispositivo resuelven al mismo
     * registro; un dispositivo ya ligado a otra cuenta se rechaza.
     */
    public Mono<MobileDevice> registerDevice(UUID userId, String deviceName, String deviceId, String platform) {
        return MutationAudit.audited(log, "ACCOUNT_GLOBAL", "REGISTER_DEVICE", userId, userId, () ->
                deviceRepo.findByDeviceIdAndUserId(deviceId, userId)
                        .flatMap(existing -> {
                            if (!userId.equals(existing.getUserId())) return Mono.error(failures.accessRequest(UNAVAILABLE));
                            existing.markSeen(null);
                            return deviceRepo.save(existing);
                        })
                        .switchIfEmpty(Mono.defer(() -> deviceRepo.registerIfAbsent(
                                        new MobileDevice(userId, deviceName, deviceId, platform, null))
                                .flatMap(stored -> userId.equals(stored.getUserId())
                                        ? Mono.just(stored)
                                        : Mono.<MobileDevice>error(failures.accessRequest(UNAVAILABLE))))));
    }

    public Mono<MobileSessionTokens> open(UUID userId, MobileDevice device) {
        if (!userId.equals(device.getUserId())) {
            return Mono.error(failures.accessRequest(UNAVAILABLE));
        }
        MobileSession session = new MobileSession(userId, device.getId(), newRefreshToken(), refreshExpiry(), null, null);
        return sessionRepo.save(session).flatMap(saved -> issue(saved, device));
    }

    /** Rotación: el token anterior deja de servir y la sesión emite credenciales nuevas. */
    public Mono<MobileSessionTokens> rotate(MobileSession session) {
        return deviceRepo.findByIdAndUserId(session.getDeviceId(), session.getUserId())
                .switchIfEmpty(Mono.error(failures.sessionExpired("Dispositivo de sesión no disponible")))
                .flatMap(device -> {
                    session.rotate(newRefreshToken(), refreshExpiry());
                    return sessionRepo.save(session).flatMap(saved -> issue(saved, device));
                });
    }

    private LocalDateTime refreshExpiry() {
        return LocalDateTime.now(BUSINESS_ZONE).plusHours(credentials.refreshTokenExpHours());
    }

    private static String newRefreshToken() {
        return UUID.randomUUID() + "-" + UUID.randomUUID();
    }

    private Mono<MobileSessionTokens> issue(MobileSession session, MobileDevice device) {
        Instant now = Instant.now();
        Instant accessExp = now.plusMillis(credentials.accessTokenExpMs());
        return credentials.issueToken(session.getUserId(), device.getId(), session.getId(), device.getDeviceName(), now, accessExp)
                .map(access -> new MobileSessionTokens(access, session.getRefreshToken(),
                        credentials.accessTokenExpMs() / MILLIS_PER_SECOND));
    }
}
