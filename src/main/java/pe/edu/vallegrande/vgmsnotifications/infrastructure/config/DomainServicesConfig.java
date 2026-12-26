package pe.edu.vallegrande.vgmsnotifications.infrastructure.config;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import pe.edu.vallegrande.vgmsnotifications.domain.model.BusinessErrors;

/** Registers the framework-free domain error factory required by application services. */
@Configuration
public class DomainServicesConfig {
    @Bean
    public BusinessErrors businessErrors() {
        return new BusinessErrors();
    }
}
