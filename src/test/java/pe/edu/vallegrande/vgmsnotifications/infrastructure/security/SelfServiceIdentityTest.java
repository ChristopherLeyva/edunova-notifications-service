package pe.edu.vallegrande.vgmsnotifications.infrastructure.security;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.context.ReactiveSecurityContextHolder;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationToken;
import pe.edu.vallegrande.vgmsnotifications.domain.exception.BusinessException;
import pe.edu.vallegrande.vgmsnotifications.domain.exception.UnauthenticatedException;
import reactor.test.StepVerifier;

/**
 * El front envia el id del registro en vg-ms-user y la base de datos guarda ese id,
 * mientras que el token trae el sub de Keycloak: la identidad autenticada es el id que
 * resolvio el gateway; el sub solo se usa cuando la peticion no llego por el gateway.
 */
class SelfServiceIdentityTest {

    private final UUID institutionalId = UUID.randomUUID();
    private final UUID keycloakSub = UUID.randomUUID();
    private final Jwt jwt = Jwt.withTokenValue("verified")
            .header("alg", "none")
            .claim("sub", keycloakSub.toString())
            .build();
    private final JwtAuthenticationToken authentication = new JwtAuthenticationToken(jwt,
            List.of(new SimpleGrantedAuthority("ROLE_DIRECTOR")));

    @Test
    @DisplayName("la identidad del gateway manda sobre el sub del token")
    void gatewayIdentityWinsOverTokenSubject() {
        StepVerifier.create(SelfServiceIdentity.currentUser()
                        .contextWrite(ReactiveSecurityContextHolder.withAuthentication(authentication))
                        .contextWrite(ctx -> ctx.put(RequestUser.KEY, institutionalId)))
                .assertNext(id -> assertThat(id).isEqualTo(institutionalId))
                .verifyComplete();
    }

    @Test
    @DisplayName("la bandeja propia se consulta con el id institucional")
    void ownResourceIsAuthorizedWithTheInstitutionalId() {
        StepVerifier.create(SelfServiceIdentity.verifiedUser(institutionalId)
                        .contextWrite(ReactiveSecurityContextHolder.withAuthentication(authentication))
                        .contextWrite(ctx -> ctx.put(RequestUser.KEY, institutionalId)))
                .assertNext(id -> assertThat(id).isEqualTo(institutionalId))
                .verifyComplete();
    }

    @Test
    @DisplayName("el id de otro usuario sigue rechazado con la identidad del gateway")
    void foreignResourceIsStillDenied() {
        StepVerifier.create(SelfServiceIdentity.verifiedUser(UUID.randomUUID())
                        .contextWrite(ReactiveSecurityContextHolder.withAuthentication(authentication))
                        .contextWrite(ctx -> ctx.put(RequestUser.KEY, institutionalId)))
                .expectErrorSatisfies(error -> assertThat(error)
                        .isInstanceOf(BusinessException.class)
                        .hasMessageContaining("propia"))
                .verify();
    }

    @Test
    @DisplayName("sin peticion del gateway se cae al sub del token")
    void tokenSubjectIsTheFallbackWithoutGatewayIdentity() {
        StepVerifier.create(SelfServiceIdentity.currentUser()
                        .contextWrite(ReactiveSecurityContextHolder.withAuthentication(authentication)))
                .assertNext(id -> assertThat(id).isEqualTo(keycloakSub))
                .verifyComplete();
    }

    @Test
    @DisplayName("sin sesion no hay identidad")
    void unauthenticatedRequestHasNoIdentity() {
        StepVerifier.create(SelfServiceIdentity.currentUser())
                .expectError(UnauthenticatedException.class)
                .verify();
    }
}
