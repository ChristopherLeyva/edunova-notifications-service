package pe.edu.vallegrande.vgmsnotifications.infrastructure.adapter.out.client.security.mapper;

import java.util.Arrays;
import java.util.Set;
import java.util.stream.Collectors;
import pe.edu.vallegrande.vgmsnotifications.domain.exception.DependencyFailureException;
import pe.edu.vallegrande.vgmsnotifications.infrastructure.adapter.out.client.security.dto.ServiceTokenResponse;

public final class ServiceTokenMapper {
    private ServiceTokenMapper() { }

    public static String accessToken(ServiceTokenResponse response, String requiredScope) {
        Set<String> granted = response.scope() == null ? Set.of()
                : Arrays.stream(response.scope().split("\\s+")).collect(Collectors.toSet());
        if (response.accessToken() == null || response.accessToken().isBlank()
                || !"Bearer".equalsIgnoreCase(response.tokenType()) || response.expiresIn() <= 10
                || !granted.containsAll(Arrays.asList(requiredScope.split("\\s+")))) {
            throw new DependencyFailureException("El proveedor no concedió la credencial de servicio requerida");
        }
        return response.accessToken();
    }
    /** The token endpoint response is bound here; signature validation belongs to each receiver. */
    public static String requireTenant(String token, java.util.Optional<java.util.UUID> requestedTenant) {
        try {
            var claims = com.nimbusds.jwt.JWTParser.parse(token).getJWTClaimsSet();
            String raw = claims.getStringClaim("tenant_id");
            if (raw == null) raw = claims.getStringClaim("tenantId");
            if (raw == null || !raw.matches("[0-9a-fA-F]{8}-[0-9a-fA-F]{4}-[0-9a-fA-F]{4}-[0-9a-fA-F]{4}-[0-9a-fA-F]{12}")) throw new java.text.ParseException("tenant", 0);
            java.util.UUID tenant = java.util.UUID.fromString(raw);
            if (tenant.equals(new java.util.UUID(0, 0)) || requestedTenant.filter(id -> !id.equals(tenant)).isPresent()) {
                throw new java.text.ParseException("tenant", 0);
            }
            return token;
        } catch (java.text.ParseException invalid) {
            throw new DependencyFailureException("La credencial de servicio no corresponde a la institución requerida");
        }
    }
}
