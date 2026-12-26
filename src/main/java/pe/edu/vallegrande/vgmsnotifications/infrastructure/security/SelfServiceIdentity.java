package pe.edu.vallegrande.vgmsnotifications.infrastructure.security;

import pe.edu.vallegrande.vgmsnotifications.domain.vo.FailureReason;
import pe.edu.vallegrande.vgmsnotifications.domain.exception.BusinessException;
import pe.edu.vallegrande.vgmsnotifications.domain.exception.UnauthenticatedException;
import java.util.UUID;
import org.springframework.security.core.context.ReactiveSecurityContextHolder;
import reactor.core.publisher.Mono;

/** El userId enviado por un cliente no sustituye a la identidad autenticada. */
public final class SelfServiceIdentity {

    private static final UnauthenticatedException UNAUTHENTICATED =
            new UnauthenticatedException("Se requiere un usuario autenticado");

    private SelfServiceIdentity() { }

    public static Mono<UUID> verifiedUser(UUID requested) {
        return currentUser().flatMap(actual -> actual.equals(requested) ? Mono.just(actual)
                : Mono.error(new BusinessException(FailureReason.ACCESS_DENIED, "Solo puedes consultar o modificar tu propia bandeja")));
    }

    public static Mono<UUID> currentUser() {
        return ReactiveSecurityContextHolder.getContext()
                .switchIfEmpty(Mono.error(UNAUTHENTICATED))
                .flatMap(context -> {
                    var auth = context.getAuthentication();
                    if (auth == null || !auth.isAuthenticated()) {
                        return Mono.error(UNAUTHENTICATED);
                    }
                    // El id institucional estampado por el gateway manda: el front y la
                    // base de datos usan ese id, no el sub de Keycloak del token.
                    return RequestUser.getCurrentUserId()
                            .flatMap(Mono::justOrEmpty)
                            .switchIfEmpty(Mono.fromSupplier(
                                    () -> AuthenticatedUserId.resolve(auth.getPrincipal())));
                });
    }

    public static Mono<Boolean> isGlobalAdmin() {
        return ReactiveSecurityContextHolder.getContext().map(context -> {
            var auth = context.getAuthentication();
            return auth != null && auth.getAuthorities().stream().anyMatch(a -> "ROLE_ADMIN".equals(a.getAuthority()));
        }).defaultIfEmpty(false);
    }
}
