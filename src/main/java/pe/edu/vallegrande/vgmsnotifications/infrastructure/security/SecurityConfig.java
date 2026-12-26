package pe.edu.vallegrande.vgmsnotifications.infrastructure.security;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import pe.edu.vallegrande.vgmsnotifications.infrastructure.adapter.out.client.security.JwtEventPublisherClientAdapter;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.core.convert.converter.Converter;
import org.springframework.security.authentication.AbstractAuthenticationToken;
import org.springframework.security.config.annotation.web.reactive.EnableWebFluxSecurity;
import org.springframework.security.config.web.server.SecurityWebFiltersOrder;
import org.springframework.security.config.web.server.ServerHttpSecurity;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.jwt.NimbusReactiveJwtDecoder;
import org.springframework.security.oauth2.jwt.ReactiveJwtDecoder;
import org.springframework.security.oauth2.jwt.JwtValidators;
import org.springframework.security.oauth2.jwt.JwtClaimValidator;
import org.springframework.security.oauth2.core.DelegatingOAuth2TokenValidator;
import org.springframework.http.HttpMethod;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationToken;
import org.springframework.security.web.server.SecurityWebFilterChain;
import reactor.core.publisher.Mono;

@Configuration
@EnableWebFluxSecurity
public class SecurityConfig {

    @Value("${spring.security.oauth2.resourceserver.jwt.jwk-set-uri}")
    private String keycloakJwkSetUri;

    @Value("${spring.security.oauth2.resourceserver.jwt.issuer-uri}")
    private String issuer;

    @Value("${spring.security.oauth2.resourceserver.jwt.audience}")
    private String audience;

    private final JwtEventPublisherClientAdapter eventPublisher;

    public SecurityConfig(JwtEventPublisherClientAdapter eventPublisher) {
        this.eventPublisher = eventPublisher;
    }

    @Bean
    public GatewayTrustWebFilter gatewayTrustWebFilter(
            @Value("${internal-secret:}") String internalSecret,
            @Value("${jwt.mobile-secret:}") String mobileSecret) {
        return new GatewayTrustWebFilter(internalSecret, mobileSecret);
    }

    @Bean
    @org.springframework.core.annotation.Order(org.springframework.core.Ordered.HIGHEST_PRECEDENCE)
    public SecurityAuditWebFilter securityAuditWebFilter() {
        return new SecurityAuditWebFilter();
    }

    @Bean
    public ApiAuthenticationErrors apiAuthenticationErrors(com.fasterxml.jackson.databind.ObjectMapper json) {
        return new ApiAuthenticationErrors(json);
    }

    @Bean
    public SecurityWebFilterChain securityWebFilterChain(
            ServerHttpSecurity http, GatewayTrustWebFilter gatewayTrustWebFilter, ApiAuthenticationErrors errors) {
        http
            .csrf(ServerHttpSecurity.CsrfSpec::disable)
            .exceptionHandling(spec -> spec.authenticationEntryPoint(errors).accessDeniedHandler(errors))
            .httpBasic(ServerHttpSecurity.HttpBasicSpec::disable)
            .formLogin(ServerHttpSecurity.FormLoginSpec::disable)
            .addFilterBefore(new MobileAccessRateWebFilter(), SecurityWebFiltersOrder.AUTHENTICATION)
            .addFilterBefore(gatewayTrustWebFilter, SecurityWebFiltersOrder.AUTHENTICATION)
            .addFilterAfter(new TenantClaimWebFilter(gatewayTrustWebFilter), SecurityWebFiltersOrder.AUTHENTICATION)
            .authorizeExchange(exchanges -> {
                configureAccessAndPublishing(exchanges);
                configureManagementAndFamilyResources(exchanges);
                configureConversationAndInboxResources(exchanges);
            })
            .oauth2ResourceServer(oauth2 -> oauth2
                .authenticationEntryPoint(errors).accessDeniedHandler(errors)
                .jwt(jwt -> jwt.jwtAuthenticationConverter(jwtAuthenticationConverter()))
            );
        return http.build();
    }

    private void configureAccessAndPublishing(ServerHttpSecurity.AuthorizeExchangeSpec exchanges) {
        exchanges
                .pathMatchers("/actuator/**").hasRole("ADMIN")
                .pathMatchers(HttpMethod.GET, "/v3/api-docs/**", "/swagger-ui.html", "/swagger-ui/**").hasRole("ADMIN")
                .pathMatchers(HttpMethod.POST, pe.edu.vallegrande.vgmsnotifications.infrastructure.adapter.in.rest.controller.InternalMobileSessionRest.INTROSPECTION_PATH, pe.edu.vallegrande.vgmsnotifications.infrastructure.adapter.in.rest.controller.InternalMobileSessionRest.LEGACY_INTROSPECTION_PATH).hasRole("GATEWAY")
                .pathMatchers(HttpMethod.POST, "/api/v1/mobile/auth/access-requests",
                        "/api/v1/mobile/auth/access-requests/*/enter", "/api/v1/mobile/auth/refresh").permitAll()
                .pathMatchers(HttpMethod.GET, "/api/v1/mobile/auth/access-requests/*/status").permitAll()
                .pathMatchers(HttpMethod.GET, "/api/v1/notifications/access-requests").hasAnyRole("ADMIN", "DIRECTOR")
                .pathMatchers(HttpMethod.POST, "/api/v1/notifications/access-requests/*/approve",
                        "/api/v1/notifications/access-requests/*/reject").hasAnyRole("ADMIN", "DIRECTOR")
                .pathMatchers(HttpMethod.POST, "/api/v1/notifications/deliveries")
                        .hasAnyRole("ADMIN", "DIRECTOR", "COORDINATOR", "SECRETARY", "DEVELOPER", "TEACHER", "GATEWAY")
                .pathMatchers(HttpMethod.POST, "/api/v1/notifications/broadcasts")
                        .hasAnyRole("ADMIN", "DIRECTOR", "COORDINATOR", "SECRETARY", "DEVELOPER", "TEACHER")
                .pathMatchers(HttpMethod.GET, "/api/v1/notifications/broadcasts/recipients")
                        .hasAnyRole("ADMIN", "DIRECTOR", "COORDINATOR", "SECRETARY", "DEVELOPER")
                .pathMatchers(HttpMethod.GET, "/api/v1/notifications/history",
                        "/api/v1/notifications/dashboard", "/api/v1/notifications/dashboard/engagement",
                        "/api/v1/notifications/dashboard/trends", "/api/v1/notifications/events")
                        .hasAnyRole("ADMIN", "DIRECTOR", "COORDINATOR", "SECRETARY", "DEVELOPER")
                .pathMatchers(HttpMethod.POST, "/api/v1/notifications/events")
                        .hasAuthority(JwtEventPublisherClientAdapter.PUBLISH_AUTHORITY)
                .pathMatchers(HttpMethod.GET, "/api/v1/mobile/justifications/pending")
                        .hasAnyRole("ADMIN", "DIRECTOR", "COORDINATOR", "SECRETARY", "DEVELOPER");
    }

    private void configureManagementAndFamilyResources(ServerHttpSecurity.AuthorizeExchangeSpec exchanges) {
        exchanges
                .pathMatchers(HttpMethod.POST, "/api/v1/mobile/justifications/*/approve",
                        "/api/v1/mobile/justifications/*/reject")
                        .hasAnyRole("ADMIN", "DIRECTOR", "COORDINATOR", "SECRETARY", "DEVELOPER")
                .pathMatchers(HttpMethod.GET, "/api/v1/notifications/acknowledgments/*/responses", "/api/v1/notifications/acknowledgments/*/stats")
                        .hasAnyRole("ADMIN", "DIRECTOR", "COORDINATOR", "SECRETARY", "DEVELOPER")
                .pathMatchers(HttpMethod.GET, "/api/v1/mobile/sessions", "/api/v1/mobile/devices", "/api/v1/mobile/attendances/summary",
                        "/api/v1/mobile/justifications/absences", "/api/v1/mobile/justifications/my").hasRole("PARENT")
                .pathMatchers(HttpMethod.POST, "/api/v1/mobile/justifications", "/api/v1/mobile/justifications/evidence",
                        "/api/v1/mobile/auth/logout").hasRole("PARENT")
                .pathMatchers(HttpMethod.PUT, "/api/v1/mobile/devices/*").hasRole("PARENT")
                .pathMatchers(HttpMethod.DELETE, "/api/v1/mobile/sessions/*", "/api/v1/mobile/devices/*").hasRole("PARENT")
                .pathMatchers(HttpMethod.PUT, "/api/v1/notifications/conversations/*/pin",
                        "/api/v1/notifications/conversations/*/restore", "/api/v1/notifications/conversations/*")
                        .hasAnyRole("ADMIN", "DIRECTOR")
                .pathMatchers(HttpMethod.DELETE, "/api/v1/notifications/conversations/*", "/api/v1/notifications/conversations/*/trash")
                        .hasAnyRole("ADMIN", "DIRECTOR")
                // Conversation context reads: institution and personal profile for staff and
                // parents (mobile); the participant directory is staff-only
                // (ConversationAccessPolicy.canBrowseFamilies).
                .pathMatchers(HttpMethod.GET, "/api/v1/notifications/conversations/institution",
                        "/api/v1/notifications/conversations/profile")
                        .hasAnyRole("ADMIN", "DIRECTOR", "COORDINATOR", "SECRETARY", "DEVELOPER", "TEACHER", "AUXILIARY", "PARENT")
                .pathMatchers(HttpMethod.GET, "/api/v1/notifications/conversations/participants")
                        .hasAnyRole("ADMIN", "DIRECTOR", "COORDINATOR", "SECRETARY", "DEVELOPER", "TEACHER", "AUXILIARY");
    }

    private void configureConversationAndInboxResources(ServerHttpSecurity.AuthorizeExchangeSpec exchanges) {
        exchanges
                .pathMatchers(HttpMethod.GET, "/api/v1/notifications/inbox/users/*", "/api/v1/notifications/inbox/users/*/count",
                        "/api/v1/notifications/history/users/*", "/api/v1/notifications/acknowledgments/*/check",
                        "/api/v1/notifications/conversations", "/api/v1/notifications/conversations/*",
                        "/api/v1/notifications/conversations/*/messages", "/api/v1/notifications/conversations/*/context").hasAnyRole("ADMIN", "DIRECTOR", "COORDINATOR", "SECRETARY", "DEVELOPER", "TEACHER", "AUXILIARY", "PARENT")
                .pathMatchers(HttpMethod.POST, "/api/v1/notifications/conversations") // API5 Broken Function Level Authorization: staff only
                        .hasAnyRole("ADMIN", "DIRECTOR", "COORDINATOR", "SECRETARY", "DEVELOPER", "TEACHER", "AUXILIARY")
                // Acknowledgments are guardian operations, never a technical or staff privilege.
                .pathMatchers(HttpMethod.POST, "/api/v1/notifications/acknowledgments/*/confirm", "/api/v1/notifications/acknowledgments/*/respond")
                        .hasRole("PARENT") // API5 Broken Function Level Authorization: PARENT only
                // School participants may exchange their own messages; DEVELOPER grants no chat rights.
                .pathMatchers(HttpMethod.POST, "/api/v1/notifications/conversations/*/messages")
                        .hasAnyRole("ADMIN", "DIRECTOR", "COORDINATOR", "SECRETARY", "TEACHER", "AUXILIARY", "PARENT")
                // Inbox read-status mutations are self-service; the use case verifies ownership and tenant.
                .pathMatchers(HttpMethod.PUT, "/api/v1/notifications/inbox/*/read", "/api/v1/notifications/inbox/read-all")
                        .hasAnyRole("ADMIN", "DIRECTOR", "COORDINATOR", "SECRETARY", "DEVELOPER", "TEACHER", "AUXILIARY", "PARENT")
                .pathMatchers(HttpMethod.PUT, "/api/v1/notifications/conversations/*/read",
                        "/api/v1/notifications/conversations/*/messages/*",
                        "/api/v1/notifications/conversations/*/messages/*/restore").hasAnyRole("ADMIN", "DIRECTOR", "COORDINATOR", "SECRETARY", "TEACHER", "AUXILIARY", "PARENT")
                .pathMatchers(HttpMethod.DELETE, "/api/v1/notifications/conversations/*/messages/*/trash").hasAnyRole("ADMIN", "DIRECTOR", "COORDINATOR", "SECRETARY", "TEACHER", "AUXILIARY", "PARENT")
                .anyExchange().denyAll(); // deny by default
    }

    @Bean
    public ReactiveJwtDecoder reactiveJwtDecoder() { // API2 Broken Authentication
        var decoder = NimbusReactiveJwtDecoder.withJwkSetUri(keycloakJwkSetUri).build(); // JWKS: Keycloak public keys
        decoder.setJwtValidator(new DelegatingOAuth2TokenValidator<>(
                JwtValidators.createDefaultWithIssuer(issuer), // iss: who issued it
                new JwtClaimValidator<java.util.List<String>>("aud", values -> values != null && values.contains(audience)), // aud: who it is for
                new JwtClaimValidator<Object>("exp", java.util.Objects::nonNull), // exp: when it expires
                new JwtClaimValidator<String>("sub", value -> value != null // sub: user id (UUID)
                        && value.matches("[0-9a-fA-F]{8}-[0-9a-fA-F]{4}-[0-9a-fA-F]{4}-[0-9a-fA-F]{4}-[0-9a-fA-F]{12}"))));
        return decoder;
    }

    private Converter<Jwt, Mono<AbstractAuthenticationToken>> jwtAuthenticationConverter() {
        return jwt -> {
            java.util.Collection<org.springframework.security.core.GrantedAuthority> authorities =
                    eventPublisher.isConfiguredServiceAccount(jwt)
                            ? java.util.List.of(new SimpleGrantedAuthority(JwtEventPublisherClientAdapter.PUBLISH_AUTHORITY))
                            : JwtRoleConverter.fromJwt(jwt);
            return Mono.just(new JwtAuthenticationToken(jwt, authorities));
        };
    }
}
