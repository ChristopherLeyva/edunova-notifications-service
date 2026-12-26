package pe.edu.vallegrande.vgmsnotifications.domain.port.in;

import pe.edu.vallegrande.vgmsnotifications.domain.model.MobileAccess;
import pe.edu.vallegrande.vgmsnotifications.domain.model.result.MobileSessionTokens;
import pe.edu.vallegrande.vgmsnotifications.domain.model.MobileDevice;
import pe.edu.vallegrande.vgmsnotifications.domain.model.MobileSession;
import reactor.core.publisher.Flux;
import reactor.core.publisher.Mono;

import java.util.UUID;

public interface AuthenticateMobileUseCase {

    Mono<MobileAccess> requestAccess(
            String phoneNumber, String nationalId, String deviceName, String deviceId, String platform);

    Mono<MobileAccess> getAccessStatus(UUID requestId, String requestProof);

    Mono<MobileSessionTokens> enterAccess(UUID requestId, String requestProof);

    /** {@code institutionScope} null = alcance global (ADMIN); si no, solo esa institución (DIRECTOR). */
    default Flux<MobileAccess> listAccessRequests(String status, UUID institutionScope) {
        return listAccessRequests(status, institutionScope, pe.edu.vallegrande.vgmsnotifications.domain.vo.ListWindow.defaults());
    }
    Flux<MobileAccess> listAccessRequests(String status, UUID institutionScope, pe.edu.vallegrande.vgmsnotifications.domain.vo.ListWindow window);

    Mono<MobileAccess> approveAccessRequest(UUID requestId, UUID adminUserId, UUID institutionScope);

    Mono<MobileAccess> rejectAccessRequest(UUID requestId, UUID adminUserId, UUID institutionScope);

    Mono<MobileSessionTokens> refreshToken(String refreshToken);

    Mono<Void> logout(UUID sessionId, UUID userId);

    Flux<MobileSession> getActiveSessions(UUID userId);

    Mono<Void> closeSession(UUID sessionId, UUID userId);

    Flux<MobileDevice> getDevices(UUID userId);

    Mono<Void> updateDevice(UUID deviceId, UUID userId, String deviceName, Boolean trusted);

    Mono<Void> removeDevice(UUID deviceId, UUID userId);

    Mono<MobileSessionTokens> loginAfterDeviceCheck(UUID userId, UUID deviceId, String deviceName, String deviceIdStr, String platform, String ipAddress);
}
