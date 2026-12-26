package pe.edu.vallegrande.vgmsnotifications.infrastructure.security;

import java.util.Collection;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.stream.Collectors;
import org.springframework.security.core.GrantedAuthority;

/**
 * Un solo rol de negocio por peticion: decide la jerarquia, no el orden en que
 * Keycloak escribe los roles en el token. Un rol de gestion trae ademas
 * offline_access, default-roles-* y uma_authorization, que van antes que
 * DIRECTOR en la lista; tomar el primero dejaba al usuario sin rol de negocio.
 */
public final class BusinessRoles {

    /** Jerarquia: gana el rol de mayor rango si el token trae varios. */
    private static final List<String> PRECEDENCE = List.of(
            "ADMIN", "DEVELOPER", "DIRECTOR", "COORDINATOR", "SECRETARY",
            "TEACHER", "AUXILIARY", "PARENT", "STUDENT", "GATEWAY");

    private BusinessRoles() {
    }

    /** Rol de negocio de las autoridades, o {@code fallback} si no hay ninguno. */
    public static String resolve(Collection<? extends GrantedAuthority> authorities, String fallback) {
        if (authorities == null) {
            return fallback;
        }
        Set<String> roles = authorities.stream()
                .map(GrantedAuthority::getAuthority)
                .filter(value -> value != null && value.startsWith("ROLE_"))
                .map(value -> value.substring(5))
                .map(value -> value.toUpperCase(Locale.ROOT))
                .collect(Collectors.toSet());
        return PRECEDENCE.stream().filter(roles::contains).findFirst().orElse(fallback);
    }

    /** Igual, con el rol por defecto del sistema cuando no hay rol de negocio. */
    public static String resolve(Collection<? extends GrantedAuthority> authorities) {
        return resolve(authorities, "STUDENT");
    }
}
