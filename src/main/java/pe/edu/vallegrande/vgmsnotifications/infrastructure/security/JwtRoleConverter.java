package pe.edu.vallegrande.vgmsnotifications.infrastructure.security;

import java.util.Collection;
import java.util.List;
import java.util.Locale;
import org.springframework.security.core.GrantedAuthority;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.oauth2.jwt.Jwt;

/** Converts roles only after the token or internal gateway credential is verified. */
public final class JwtRoleConverter {
    private JwtRoleConverter() { }

    public static Collection<GrantedAuthority> fromJwt(Jwt jwt) {
        String username = jwt.getClaimAsString("preferred_username");
        if (username != null && username.startsWith("service-account-")) return List.of();
        var realm = jwt.getClaimAsMap("realm_access");
        return realm != null && realm.get("roles") instanceof List<?> roles ? authorities(roles) : List.of();
    }

    public static Collection<GrantedAuthority> authorities(List<?> roles) {
        return roles.stream().filter(String.class::isInstance).map(String.class::cast)
                .map(String::trim).map(value -> value.toUpperCase(Locale.ROOT))
                .map(value -> value.startsWith("ROLE_") ? value.substring(5) : value)
                .map(value -> "DOCENTE".equals(value) ? "TEACHER" : value)
                .filter(value -> value.matches("[A-Z][A-Z0-9_]{0,63}"))
                .map(value -> (GrantedAuthority) new SimpleGrantedAuthority("ROLE_" + value)).distinct().toList();
    }
}
