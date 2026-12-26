package pe.edu.vallegrande.vgmsnotifications.infrastructure.adapter.out.client.institution;

import java.time.Duration;
import java.util.UUID;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;
import org.springframework.web.reactive.function.client.WebClient;
import pe.edu.vallegrande.vgmsnotifications.domain.exception.DependencyFailureException;
import pe.edu.vallegrande.vgmsnotifications.domain.port.out.InstitutionClientPort;
import pe.edu.vallegrande.vgmsnotifications.domain.vo.InstitutionProfile;
import pe.edu.vallegrande.vgmsnotifications.infrastructure.adapter.out.client.institution.dto.InstitutionEnvelope;
import pe.edu.vallegrande.vgmsnotifications.infrastructure.adapter.out.client.institution.mapper.InstitutionMapper;
import pe.edu.vallegrande.vgmsnotifications.infrastructure.config.DependencyClientConfig;
import reactor.core.publisher.Mono;

@Component
public class InstitutionClientAdapter implements InstitutionClientPort {
    private static final Duration TIMEOUT = Duration.ofSeconds(10);
    private final WebClient client;
    public InstitutionClientAdapter(WebClient.Builder builder,
            @Value("${services.institution-url:http://vg-ms-institution:5096}") String baseUrl,
            pe.edu.vallegrande.vgmsnotifications.domain.port.out.ServiceIdentityClientPort identities) {
        client = DependencyClientConfig.translateErrors(builder.clone()).baseUrl(baseUrl)
                .filter(DependencyClientConfig.relayUserToken())
                .filter(DependencyClientConfig.serviceCredential(identities, "institution", false)).build();
    }
    @Override
    public Mono<InstitutionProfile> getInstitution(UUID id) {
        return client.get().uri("/api/v1/institutions/{id}", id).retrieve().bodyToMono(InstitutionEnvelope.class)
                .transform(DependencyClientConfig::requireResponse)
                .flatMap(body -> body.success() && body.data() != null && id.equals(body.data().id())
                        && body.data().name() != null && !body.data().name().isBlank()
                        ? Mono.just(InstitutionMapper.toDomain(body.data()))
                        : Mono.error(new DependencyFailureException("Institution no confirmó la institución solicitada")))
                .timeout(TIMEOUT).onErrorMap(DependencyClientConfig::translate);
    }
}
