package pe.edu.vallegrande.vgmsnotifications.domain.port.out;

import pe.edu.vallegrande.vgmsnotifications.domain.model.result.VerifiedMobileCredential;
import reactor.core.publisher.Mono;

public interface MobileCredentialVerifierClientPort {
    Mono<VerifiedMobileCredential> verify(String token);
}
