package pe.edu.vallegrande.vgmsnotifications.infrastructure.security;
import pe.edu.vallegrande.vgmsnotifications.infrastructure.adapter.out.client.security.SecurityCallerClientAdapter;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.UUID;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import reactor.test.StepVerifier;

/**
 * resolveWithTenant se usa en las llamadas a attendance, que ya no hardcodean
 * SECRETARY. La ausencia de sede se representa con cadena vacia porque Reactor
 * prohibe defaultIfEmpty(null): pasarlo a null devolvia NPE en cada peticion.
 */
class SecurityCallerAdapterTest {

    @Test
    @DisplayName("sin tenant en el contexto no revienta y devuelve sede nula")
    void missingTenantDoesNotThrow() {
        var identityProvider = new SecurityCallerClientAdapter(new pe.edu.vallegrande.vgmsnotifications.domain.model.BusinessErrors());
        StepVerifier.create(identityProvider.resolveWithTenant())
                .assertNext(l -> assertThat(l.tenantId()).isNull())
                .verifyComplete();
    }

    @Test
    @DisplayName("con tenant en el contexto lo devuelve")
    void verifiedTenantIsReturned() {
        var schoolId = UUID.randomUUID();
        var identityProvider = new SecurityCallerClientAdapter(new pe.edu.vallegrande.vgmsnotifications.domain.model.BusinessErrors());
        StepVerifier.create(identityProvider.resolveWithTenant()
                        .contextWrite(ctx -> ctx.put(RequestTenant.KEY, schoolId)))
                .assertNext(l -> assertThat(l.tenantId()).isEqualTo(schoolId.toString()))
                .verifyComplete();
    }

    @Test
    @DisplayName("una sede en blanco se trata como ausente")
    void blankTenantIsAbsent() {
        var identityProvider = new SecurityCallerClientAdapter(new pe.edu.vallegrande.vgmsnotifications.domain.model.BusinessErrors());
        StepVerifier.create(identityProvider.resolveWithTenant()
                        .contextWrite(ctx -> ctx.put(RequestTenant.KEY, (Object) "")))
                .assertNext(l -> assertThat(l.hasTenant()).isFalse())
                .verifyComplete();
    }

    @Test
    @DisplayName("el id estampado por el gateway es el que se presenta en las llamadas internas")
    void gatewayInstitutionalIdIsTheCaller() {
        UUID institutionalId = UUID.randomUUID();
        UUID keycloakSub = UUID.randomUUID();
        var jwt = org.springframework.security.oauth2.jwt.Jwt.withTokenValue("verified")
                .header("alg", "none").claim("sub", keycloakSub.toString()).build();
        var auth = new org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationToken(
                jwt, java.util.List.of(new org.springframework.security.core.authority.SimpleGrantedAuthority("ROLE_DIRECTOR")));
        var identityProvider = new SecurityCallerClientAdapter(new pe.edu.vallegrande.vgmsnotifications.domain.model.BusinessErrors());

        StepVerifier.create(identityProvider.requireAuthenticated()
                        .contextWrite(ctx -> ctx.put(RequestUser.KEY, institutionalId))
                        .contextWrite(org.springframework.security.core.context.ReactiveSecurityContextHolder
                                .withAuthentication(auth)))
                .assertNext(caller -> assertThat(caller.userId()).isEqualTo(institutionalId))
                .verifyComplete();
    }
}
