package pe.edu.vallegrande.vgmsnotifications.application.usecase;

import static pe.edu.vallegrande.vgmsnotifications.domain.model.NotificationDefaults.BUSINESS_ZONE;

import pe.edu.vallegrande.vgmsnotifications.domain.model.UserRole;
import java.time.Instant;
import org.springframework.stereotype.Service;
import pe.edu.vallegrande.vgmsnotifications.domain.model.result.MobileSessionIdentity;
import pe.edu.vallegrande.vgmsnotifications.domain.port.in.IntrospectMobileSessionUseCase;
import pe.edu.vallegrande.vgmsnotifications.domain.port.out.MobileCredentialVerifierClientPort;
import pe.edu.vallegrande.vgmsnotifications.domain.port.out.MobileSessionRepositoryPort;
import pe.edu.vallegrande.vgmsnotifications.domain.port.out.UserClientPort;
import pe.edu.vallegrande.vgmsnotifications.domain.exception.SessionExpiredException;
import reactor.core.publisher.Mono;

/** Rechecks revocation and the current institutional parent identity on every call. */
@Service
public class MobileSessionIntrospectionService implements IntrospectMobileSessionUseCase {
    private final MobileCredentialVerifierClientPort credentials;
    private final MobileSessionRepositoryPort sessions;
    private final UserClientPort users;

    public MobileSessionIntrospectionService(MobileCredentialVerifierClientPort credentials,
            MobileSessionRepositoryPort sessions, UserClientPort users) {
        this.credentials = credentials;
        this.sessions = sessions;
        this.users = users;
    }

    @Override
    public Mono<MobileSessionIdentity> introspect(String token) {
        return credentials.verify(token).flatMap(credential -> sessions.findByIdAndUserId(credential.sessionId(), credential.userId())
                .filter(session -> session.isActive() && session.getClosedAt() == null && session.getExpiresAt() != null
                        && !session.isExpired() && credential.userId().equals(session.getUserId())
                        && credential.deviceId().equals(session.getDeviceId()))
                .flatMap(session -> users.getConversationContact(credential.userId())
                        .filter(parent -> credential.userId().equals(parent.id()) && parent.active()
                                && UserRole.PARENT.matches(parent.role()) && parent.tenantId() != null
                                && !parent.tenantId().equals(new java.util.UUID(0, 0)))
                        .map(parent -> {
                            Instant sessionExpiry = session.getExpiresAt().atZone(BUSINESS_ZONE).toInstant();
                            Instant expiry = credential.expiresAt().isBefore(sessionExpiry)
                                    ? credential.expiresAt() : sessionExpiry;
                            return new MobileSessionIdentity(parent.id(), parent.tenantId(), session.getId(),
                                    session.getDeviceId(), credential.issuedAt(), expiry, UserRole.PARENT.name());
                        })))
                .switchIfEmpty(Mono.error(new SessionExpiredException("Sesión móvil no válida")));
    }
}
