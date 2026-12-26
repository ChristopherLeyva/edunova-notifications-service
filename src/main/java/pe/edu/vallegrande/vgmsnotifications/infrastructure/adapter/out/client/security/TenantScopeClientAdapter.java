package pe.edu.vallegrande.vgmsnotifications.infrastructure.adapter.out.client.security;

import java.util.Optional;
import java.util.UUID;
import org.springframework.stereotype.Component;
import pe.edu.vallegrande.vgmsnotifications.domain.port.out.TenantScopeClientPort;
import pe.edu.vallegrande.vgmsnotifications.infrastructure.security.RequestTenant;
import reactor.core.publisher.Mono;

@Component
public class TenantScopeClientAdapter implements TenantScopeClientPort {
    @Override
    public Mono<Optional<UUID>> currentTenantId() {
        return RequestTenant.getCurrentTenantId();
    }
}
