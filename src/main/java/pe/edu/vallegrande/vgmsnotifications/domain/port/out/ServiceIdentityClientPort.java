package pe.edu.vallegrande.vgmsnotifications.domain.port.out;

import reactor.core.publisher.Mono;

public interface ServiceIdentityClientPort {
    Mono<String> token(String destination);
}
