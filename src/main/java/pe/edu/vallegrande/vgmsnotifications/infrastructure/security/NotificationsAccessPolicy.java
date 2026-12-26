package pe.edu.vallegrande.vgmsnotifications.infrastructure.security;

import pe.edu.vallegrande.vgmsnotifications.domain.vo.FailureReason;
import pe.edu.vallegrande.vgmsnotifications.domain.exception.BusinessException;
import java.util.Locale;
import java.util.Set;
import org.springframework.stereotype.Component;
import org.springframework.security.core.GrantedAuthority;
import org.springframework.security.core.context.ReactiveSecurityContextHolder;
import pe.edu.vallegrande.vgmsnotifications.domain.exception.UnauthenticatedException;
import java.util.UUID;
import pe.edu.vallegrande.vgmsnotifications.domain.port.out.CallerClientPort;
import reactor.core.publisher.Mono;

/** Shared access rule: ADMIN is global; management roles require a resolved tenant. */
@Component
public class NotificationsAccessPolicy {
    private static final Set<String> MANAGER_ROLES = Set.of(
            "ADMIN", "DEVELOPER", "DIRECTOR", "COORDINATOR", "SECRETARY");

    private static final Set<String> RECIPIENT_READER_ROLES = Set.of(
            "ADMIN", "DIRECTOR", "COORDINATOR", "SECRETARY", "DEVELOPER");

    private static final Set<String> JUSTIFICATION_STAFF_ROLES = Set.of(
            "ADMIN", "DIRECTOR", "COORDINATOR", "COORDINADOR", "SECRETARY", "SECRETARIA", "DEVELOPER");

    private final CallerClientPort caller;

    public NotificationsAccessPolicy(CallerClientPort caller) {
        this.caller = caller;
    }

    private static java.util.Optional<UUID> tenantOf(CallerClientPort.Caller actor) {
        if (!actor.hasTenant()) {
            return java.util.Optional.empty();
        }
        try {
            UUID tenant = UUID.fromString(actor.tenantId());
            return tenant.equals(new UUID(0, 0)) ? java.util.Optional.empty() : java.util.Optional.of(tenant);
        } catch (IllegalArgumentException invalidTenant) {
            return java.util.Optional.empty();
        }
    }

    public Mono<CallerClientPort.Caller> requireManager() {
        return caller.resolveWithTenant().flatMap(actor -> {
            String role = normalize(actor.role());
            if (!MANAGER_ROLES.contains(role)) {
                return Mono.error(new BusinessException(FailureReason.ACCESS_DENIED, "Operación reservada al personal gestor"));
            }
            if (!"ADMIN".equals(role) && !actor.hasTenant()) {
                return Mono.error(new BusinessException(FailureReason.ACCESS_DENIED, "El usuario no tiene una sede asignada"));
            }
            return Mono.just(actor);
        });
    }

    /** Sending does not grant access to management reports or access approvals. */
    public Mono<CallerClientPort.Caller> requireSender() {
        return caller.resolveWithTenant().flatMap(actor -> {
            String role = normalize(actor.role());
            if (!(MANAGER_ROLES.contains(role) || "TEACHER".equals(role))) {
                return Mono.error(new BusinessException(FailureReason.ACCESS_DENIED, "No tiene permiso para enviar avisos"));
            }
            if (!"ADMIN".equals(role) && !actor.hasTenant()) {
                return Mono.error(new BusinessException(FailureReason.ACCESS_DENIED, "El usuario no tiene una sede asignada"));
            }
            return Mono.just(actor);
        });
    }

    public Mono<CallerClientPort.Caller> requireRecipientReader() {
        return caller.resolveWithTenant().flatMap(actor -> {
            String role = normalize(actor.role());
            if (!RECIPIENT_READER_ROLES.contains(role)) {
                return Mono.error(new BusinessException(FailureReason.ACCESS_DENIED,
                        "No tiene permiso para consultar destinatarios"));
            }
            if (!"ADMIN".equals(role) && !actor.hasTenant()) {
                return Mono.error(new BusinessException(FailureReason.ACCESS_DENIED,
                        "El usuario no tiene una sede asignada"));
            }
            return Mono.just(actor);
        });
    }

    /**
     * Aprobar el acceso móvil de un apoderado: ADMIN con alcance global o
     * DIRECTOR limitado a su institución. El docente nunca autoriza dispositivos.
     * Devuelve la institución que acota la operación (vacío = global).
     */
    public Mono<java.util.Optional<UUID>> requireAccessApprover() {
        return caller.resolveWithTenant().flatMap(actor -> {
            String role = normalize(actor.role());
            if ("ADMIN".equals(role)) {
                // ADMIN trabajando en una sede queda acotado a ella; sin sede, alcance global.
                return Mono.just(tenantOf(actor));
            }
            if (!"DIRECTOR".equals(role)) {
                return Mono.error(new BusinessException(FailureReason.ACCESS_DENIED,
                        "Operación reservada al administrador o al director"));
            }
            try {
                return Mono.just(java.util.Optional.of(UUID.fromString(actor.tenantId())));
            } catch (RuntimeException invalidTenant) {
                return Mono.error(new BusinessException(FailureReason.ACCESS_DENIED,
                        "El usuario no tiene una sede asignada"));
            }
        });
    }

    public Mono<UUID> requireJustificationStaff() {
        return ReactiveSecurityContextHolder.getContext()
                .switchIfEmpty(Mono.error(new UnauthenticatedException("Se requiere un usuario autenticado")))
                .flatMap(context -> {
                    var authentication = context.getAuthentication();
                    if (authentication == null) {
                        return Mono.error(new UnauthenticatedException("Se requiere un usuario autenticado"));
                    }
                    boolean allowed = authentication.getAuthorities().stream()
                            .map(GrantedAuthority::getAuthority)
                            .map(NotificationsAccessPolicy::normalize)
                            .anyMatch(JUSTIFICATION_STAFF_ROLES::contains);
                    if (!allowed) {
                        return Mono.error(new BusinessException(FailureReason.ACCESS_DENIED,
                                "Operacion reservada al personal del colegio"));
                    }
                    // El id institucional estampado por el gateway manda sobre el sub del token.
                    return RequestUser.getCurrentUserId()
                            .flatMap(Mono::justOrEmpty)
                            .switchIfEmpty(Mono.fromSupplier(
                                    () -> AuthenticatedUserId.resolve(authentication.getPrincipal())));
                });
    }

    private static String normalize(String role) {
        if (role == null) return "";
        String normalized = role.trim().toUpperCase(Locale.ROOT);
        return normalized.startsWith("ROLE_") ? normalized.substring(5) : normalized;
    }
}
