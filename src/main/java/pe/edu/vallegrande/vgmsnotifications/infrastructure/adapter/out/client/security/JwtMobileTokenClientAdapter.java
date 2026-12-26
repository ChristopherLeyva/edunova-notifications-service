package pe.edu.vallegrande.vgmsnotifications.infrastructure.adapter.out.client.security;

import com.nimbusds.jose.JWSAlgorithm;
import com.nimbusds.jose.JWSHeader;
import com.nimbusds.jose.crypto.MACSigner;
import pe.edu.vallegrande.vgmsnotifications.infrastructure.adapter.out.client.security.dto.MobileTokenClaims;
import pe.edu.vallegrande.vgmsnotifications.infrastructure.adapter.out.client.security.mapper.MobileTokenClaimsMapper;
import com.nimbusds.jwt.SignedJWT;
import pe.edu.vallegrande.vgmsnotifications.domain.port.out.MobileTokenClientPort;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;
import reactor.core.publisher.Mono;

import javax.crypto.spec.SecretKeySpec;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.UUID;

@Component
public class JwtMobileTokenClientAdapter implements MobileTokenClientPort, pe.edu.vallegrande.vgmsnotifications.domain.port.out.MobileCredentialVerifierClientPort {
    private final MACSigner signer;
    private final com.nimbusds.jose.crypto.MACVerifier verifier;

    public JwtMobileTokenClientAdapter(@Value("${jwt.mobile-secret}") String secret) throws Exception {
        verifier = new com.nimbusds.jose.crypto.MACVerifier(secret.getBytes(StandardCharsets.UTF_8));
        signer = new MACSigner(new SecretKeySpec(secret.getBytes(StandardCharsets.UTF_8), "HmacSHA256"));
    }

    @Override
    public Mono<pe.edu.vallegrande.vgmsnotifications.domain.model.result.VerifiedMobileCredential> verify(String token) {
        return Mono.fromCallable(() -> {
            try {
                SignedJWT jwt = SignedJWT.parse(token);
                if (!JWSAlgorithm.HS256.equals(jwt.getHeader().getAlgorithm()) || !jwt.verify(verifier)) {
                    throw new IllegalArgumentException();
                }
                var claims = jwt.getJWTClaimsSet();
                Instant now = Instant.now();
                if (!"mobile".equals(claims.getStringClaim("scope")) || claims.getExpirationTime() == null
                        || claims.getIssueTime() == null || !claims.getExpirationTime().toInstant().isAfter(now)
                        || claims.getIssueTime().toInstant().isAfter(now)
                        || claims.getNotBeforeTime() != null && claims.getNotBeforeTime().toInstant().isAfter(now)) {
                    throw new IllegalArgumentException();
                }
                UUID userId = UUID.fromString(claims.getSubject());
                UUID sessionId = UUID.fromString(claims.getStringClaim("session_id"));
                UUID deviceId = UUID.fromString(claims.getStringClaim("device_id"));
                if (new UUID(0, 0).equals(userId) || new UUID(0, 0).equals(sessionId) || new UUID(0, 0).equals(deviceId)) {
                    throw new IllegalArgumentException();
                }
                return new pe.edu.vallegrande.vgmsnotifications.domain.model.result.VerifiedMobileCredential(
                        userId, sessionId, deviceId, claims.getIssueTime().toInstant(), claims.getExpirationTime().toInstant());
            } catch (Exception invalid) {
                // Never include the supplied credential or parser message in diagnostics.
                throw new pe.edu.vallegrande.vgmsnotifications.domain.exception.SessionExpiredException("Sesión móvil no válida");
            }
        });
    }

    @Override
    public Mono<String> issue(UUID userId, UUID deviceId, UUID sessionId, String deviceName,
                              Instant issuedAt, Instant expiresAt) {
        return Mono.fromCallable(() -> {
            var claims = MobileTokenClaimsMapper.toJwtClaims(
                    new MobileTokenClaims(userId, deviceId, sessionId, deviceName, issuedAt, expiresAt));
            var jwt = new SignedJWT(new JWSHeader(JWSAlgorithm.HS256), claims);
            jwt.sign(signer);
            return jwt.serialize();
        });
    }
}
