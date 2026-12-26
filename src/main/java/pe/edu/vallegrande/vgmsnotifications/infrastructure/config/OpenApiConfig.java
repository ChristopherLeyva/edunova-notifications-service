package pe.edu.vallegrande.vgmsnotifications.infrastructure.config;

import io.swagger.v3.oas.models.Components;
import io.swagger.v3.oas.models.OpenAPI;
import io.swagger.v3.oas.models.info.Info;
import io.swagger.v3.oas.models.security.SecurityRequirement;
import io.swagger.v3.oas.models.security.SecurityScheme;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

@Configuration
public class OpenApiConfig {

    @Bean
    public OpenAPI customOpenAPI() {
        var securitySchemeName = "bearerAuth";
        return new OpenAPI()
                .info(new Info()
                        .title("vg-ms-notifications API")
                        .version("1.0.0")
                        .description("Centralized notification hub for VG platform"))
                .addSecurityItem(new SecurityRequirement().addList(securitySchemeName))
                .components(new Components()
                        .addSecuritySchemes(securitySchemeName, new SecurityScheme()
                                .name(securitySchemeName)
                                .type(SecurityScheme.Type.HTTP)
                                .scheme("bearer")
                                .bearerFormat("JWT")));
    }
    @Bean
    public org.springdoc.core.customizers.OpenApiCustomizer versionedResponseContract() {
        return api -> {
            if (api.getPaths() == null) return;
            api.getPaths().forEach((path, item) -> item.readOperations().forEach(operation -> {
                if (path.startsWith("/api/") && !path.startsWith("/api/v1/") && !path.startsWith("/api/internal/")) {
                    operation.setDeprecated(true);
                }
                if (!path.startsWith("/api/v1/") || operation.getResponses() == null) return;
                operation.getResponses().forEach((status, response) -> {
                    if (status.equals("204") || response.getContent() == null) return;
                    response.getContent().forEach((mediaType, media) -> {
                        var envelope = new io.swagger.v3.oas.models.media.ObjectSchema();
                        envelope.addProperty("success", new io.swagger.v3.oas.models.media.BooleanSchema());
                        if (media.getSchema() != null) envelope.addProperty("data", media.getSchema());
                        envelope.addProperty("error", new io.swagger.v3.oas.models.media.ObjectSchema());
                        envelope.setRequired(java.util.List.of("success"));
                        media.setSchema(envelope);
                    });
                });
            }));
        };
    }
}
