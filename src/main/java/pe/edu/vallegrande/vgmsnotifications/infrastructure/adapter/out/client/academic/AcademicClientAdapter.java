package pe.edu.vallegrande.vgmsnotifications.infrastructure.adapter.out.client.academic;

import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.time.Instant;
import java.util.HexFormat;
import java.util.UUID;
import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;
import org.springframework.web.reactive.function.client.WebClient;
import pe.edu.vallegrande.vgmsnotifications.domain.exception.DependencyFailureException;
import pe.edu.vallegrande.vgmsnotifications.domain.port.out.AcademicClientPort;
import pe.edu.vallegrande.vgmsnotifications.domain.vo.AcademicCatalog;
import pe.edu.vallegrande.vgmsnotifications.infrastructure.adapter.out.client.academic.dto.AcademicCatalogResponse;
import pe.edu.vallegrande.vgmsnotifications.infrastructure.adapter.out.client.academic.mapper.AcademicCatalogMapper;
import pe.edu.vallegrande.vgmsnotifications.infrastructure.config.DependencyClientConfig;
import reactor.core.publisher.Mono;

@Component
public class AcademicClientAdapter implements AcademicClientPort {
    private static final int MIN_SECRET_LENGTH = 32;
    private final WebClient client;
    private final String secret;

    public AcademicClientAdapter(WebClient.Builder builder,
            @Value("${services.academic-url:http://vg-ms-academic:5089}") String baseUrl,
            @Value("${ACADEMIC_NOTIFICATIONS_CONTEXT_SECRET:}") String secret) {
        if (secret == null || secret.isBlank() || secret.length() < MIN_SECRET_LENGTH) {
            throw new IllegalStateException("ACADEMIC_NOTIFICATIONS_CONTEXT_SECRET requires at least " + MIN_SECRET_LENGTH + " characters");
        }
        this.client = DependencyClientConfig.translateErrors(builder.clone()).baseUrl(baseUrl)
                .filter(DependencyClientConfig.relayUserToken()).build();
        this.secret = secret;
    }

    @Override
    public Mono<AcademicCatalog> getCatalog(UUID tenantId) {
        if (tenantId == null || tenantId.equals(new UUID(0, 0))) {
            return Mono.error(new DependencyFailureException("La consulta académica requiere una institución válida"));
        }
        return Mono.defer(() -> {
            String path = "/internal/api/v1/academic/context";
            // Entrada validada y codificada como parámetro de consulta.
            String query = "tenantId=" + java.net.URLEncoder.encode(tenantId.toString(), StandardCharsets.UTF_8);
            long timestamp = Instant.now().getEpochSecond();
            String signature = sign(secret, path, query, timestamp);
            return client.get().uri(path + "?" + query)
                    .header("X-Lifecycle-Time", Long.toString(timestamp))
                    .header("X-Lifecycle-Signature", signature)
                    .retrieve().bodyToMono(AcademicCatalogResponse.class)
                    .transform(DependencyClientConfig::requireResponse)
                    .filter(value -> tenantId.equals(value.tenantId()) && value.years() != null
                            && value.grades() != null && value.sections() != null)
                    .switchIfEmpty(Mono.error(new DependencyFailureException("Catálogo académico no confirmado")))
                    .map(AcademicCatalogMapper::toDomain);
        }).timeout(Duration.ofSeconds(5)).onErrorMap(DependencyClientConfig::translate);
    }

    /** Matches Academic's existing GET/path/raw-query/timestamp HMAC protocol. */
    private static String sign(String secret, String path, String query, long timestamp) {
        try {
            Mac mac = Mac.getInstance("HmacSHA256");
            mac.init(new SecretKeySpec(secret.getBytes(StandardCharsets.UTF_8), "HmacSHA256"));
            String text = "GET\n" + path + "\n" + query + "\n" + timestamp;
            return HexFormat.of().formatHex(mac.doFinal(text.getBytes(StandardCharsets.UTF_8)));
        } catch (java.security.GeneralSecurityException error) {
            throw new DependencyFailureException("No se pudo firmar la consulta académica", error);
        }
    }
}
