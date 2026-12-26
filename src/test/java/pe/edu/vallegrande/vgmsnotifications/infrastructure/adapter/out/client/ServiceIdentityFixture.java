package pe.edu.vallegrande.vgmsnotifications.infrastructure.adapter.out.client;

import pe.edu.vallegrande.vgmsnotifications.domain.port.out.ServiceIdentityClientPort;
import pe.edu.vallegrande.vgmsnotifications.domain.exception.DependencyUnavailableException;
import reactor.core.publisher.Mono;

public final class ServiceIdentityFixture {
    private ServiceIdentityFixture() { }
    public static ServiceIdentityClientPort configured() { return destination -> Mono.just("test-service-token"); }
    public static ServiceIdentityClientPort unavailable() {
        return destination -> Mono.error(new DependencyUnavailableException("Service identity is not configured"));
    }
}
