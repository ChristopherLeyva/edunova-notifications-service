package pe.edu.vallegrande.vgmsnotifications.domain.port.out;

import pe.edu.vallegrande.vgmsnotifications.domain.vo.FailureReason;
import pe.edu.vallegrande.vgmsnotifications.domain.exception.BusinessException;
import java.util.Optional;
import java.util.UUID;
import reactor.core.publisher.Mono;

/** The verified school scope supplied by the inbound security adapter. */
public interface TenantScopeClientPort {
    String CONTEXT_KEY = "TENANT_ID";
    Mono<Optional<UUID>> currentTenantId();

    default Mono<UUID> requireTenantId() {
        return Mono.defer(this::currentTenantId).flatMap(scope -> scope.map(Mono::just)
                .orElseGet(() -> Mono.error(new BusinessException(FailureReason.ACCESS_DENIED, "Se requiere una sede válida"))));
    }
}
