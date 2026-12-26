package pe.edu.vallegrande.vgmsnotifications.infrastructure.adapter.out.client.security;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.util.Base64;
import java.util.UUID;
import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;
import pe.edu.vallegrande.vgmsnotifications.domain.port.out.MobileAccessProofClientPort;

/** Domain-separated HMAC; proof is never a session token and is never persisted or logged. */
@Component
public class HmacMobileAccessProofClientAdapter implements MobileAccessProofClientPort {
    private final SecretKeySpec key;

    public HmacMobileAccessProofClientAdapter(@Value("${jwt.mobile-secret}") String secret) {
        byte[] bytes = secret.getBytes(StandardCharsets.UTF_8);
        if (bytes.length < 32) throw new IllegalArgumentException("Mobile signing key must contain at least 32 bytes");
        key = new SecretKeySpec(bytes, "HmacSHA256");
    }

    @Override
    public String issue(UUID requestId, UUID userId, String deviceId) {
        if (requestId == null || userId == null || deviceId == null || deviceId.isBlank()) {
            throw new IllegalArgumentException("A verified mobile request is required");
        }
        try {
            Mac mac = Mac.getInstance("HmacSHA256");
            mac.init(key);
            String message = "educom-access-proof-v1\n" + requestId + "\n" + userId + "\n" + deviceId;
            return Base64.getUrlEncoder().withoutPadding().encodeToString(mac.doFinal(message.getBytes(StandardCharsets.UTF_8)));
        } catch (java.security.GeneralSecurityException error) {
            throw new IllegalStateException("Mobile request proof is unavailable", error);
        }
    }

    @Override
    public boolean matches(String proof, UUID requestId, UUID userId, String deviceId) {
        if (proof == null || !proof.matches("[A-Za-z0-9_-]{43}") || requestId == null || userId == null
                || deviceId == null || deviceId.isBlank()) return false;
        return MessageDigest.isEqual(issue(requestId, userId, deviceId).getBytes(StandardCharsets.US_ASCII),
                proof.getBytes(StandardCharsets.US_ASCII));
    }
}
