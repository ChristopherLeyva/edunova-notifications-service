package pe.edu.vallegrande.vgmsnotifications.domain.port.in;

import pe.edu.vallegrande.vgmsnotifications.domain.model.result.MobileSessionIdentity;
import reactor.core.publisher.Mono;

public interface IntrospectMobileSessionUseCase {
    Mono<MobileSessionIdentity> introspect(String token);
}
