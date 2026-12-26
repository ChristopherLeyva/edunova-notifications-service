package pe.edu.vallegrande.vgmsnotifications.infrastructure.adapter.out.client.security;

import pe.edu.vallegrande.vgmsnotifications.domain.port.out.CallerClientPort;
import pe.edu.vallegrande.vgmsnotifications.infrastructure.security.BusinessRoles;
import pe.edu.vallegrande.vgmsnotifications.infrastructure.security.RequestTenant;
import pe.edu.vallegrande.vgmsnotifications.infrastructure.security.RequestUser;
import pe.edu.vallegrande.vgmsnotifications.infrastructure.security.AuthenticatedUserId;
import pe.edu.vallegrande.vgmsnotifications.domain.vo.FailureReason;
import pe.edu.vallegrande.vgmsnotifications.domain.model.BusinessErrors;

import java.util.UUID;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.ReactiveSecurityContextHolder;
import org.springframework.security.core.context.SecurityContext;
import org.springframework.stereotype.Component;
import reactor.core.publisher.Mono;

/** Obtiene la identidad y los roles del contexto de seguridad verificado. */
@Component
public class SecurityCallerClientAdapter implements CallerClientPort {

    private final BusinessErrors failures;

    public SecurityCallerClientAdapter(BusinessErrors failures) {
        this.failures = failures;
    }

    public Mono<Caller> resolve() {
        return ReactiveSecurityContextHolder.getContext()
                .map(SecurityContext::getAuthentication)
                .filter(java.util.Objects::nonNull)
                .flatMap(auth -> RequestUser.getCurrentUserId()
                        .map(trusted -> toCaller(auth, trusted.orElse(null))))
                .defaultIfEmpty(new Caller(null, "STUDENT", null));
    }

    public Mono<Caller> requireAuthenticated() {
        return ReactiveSecurityContextHolder.getContext()
                .map(SecurityContext::getAuthentication)
                .filter(java.util.Objects::nonNull)
                .filter(Authentication::isAuthenticated)
                .flatMap(auth -> RequestUser.getCurrentUserId()
                        .map(trusted -> toCaller(auth, trusted.orElse(null))))
                .filter(identityProvider -> identityProvider.userId() != null)
                .flatMap(actor -> RequestTenant.getCurrentTenantId().map(scope -> new Caller(
                        actor.userId(), actor.role(), scope.map(UUID::toString).orElse(null))))
                .switchIfEmpty(Mono.error(
                        failures.create("Se requiere un usuario autenticado", FailureReason.UNAUTHENTICATED)));
    }

    /** Usa el identificador interno verificado; recurre al principal si no está disponible. */
    private Caller toCaller(Authentication auth, UUID trustedUserId) {
        UUID userId = trustedUserId;
        if (userId == null && auth.getPrincipal() != null) {
            try {
                userId = AuthenticatedUserId.resolve(auth.getPrincipal());
            } catch (RuntimeException ignoredError) {
                // El principal puede no ser una identidad de usuario (identidad de gateway); se deja nulo.
            }
        }
        String role = BusinessRoles.resolve(auth.getAuthorities());
        return new Caller(userId, role, null);
    }

    /** La institución se lee del contexto de Reactor, no de cabeceras del cliente. */
    public Mono<Caller> resolveWithTenant() {
        // Reactor rejects null defaults; an empty value represents absent tenant context.
        Mono<String> tenantId = RequestTenant.getCurrentTenantId()
                .map(opt -> opt.map(UUID::toString).orElse(""))
                .defaultIfEmpty("");
        return resolve().zipWith(tenantId,
                (base, s) -> new Caller(base.userId(), base.role(), s.isBlank() ? null : s));
    }
}
