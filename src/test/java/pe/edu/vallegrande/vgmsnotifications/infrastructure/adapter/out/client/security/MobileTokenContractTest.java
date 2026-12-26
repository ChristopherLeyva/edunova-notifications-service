package pe.edu.vallegrande.vgmsnotifications.infrastructure.adapter.out.client.security;

import com.nimbusds.jwt.SignedJWT;
import com.nimbusds.jose.crypto.MACVerifier;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.Date;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import static org.assertj.core.api.Assertions.assertThat;

class MobileTokenContractTest {
    @Test
    void mappedClaimsKeepTheGatewayAndMobileTokenContract() throws Exception {
        String secret = "public-test-mobile-key-at-least-32-bytes";
        UUID user = UUID.randomUUID(), device = UUID.randomUUID(), session = UUID.randomUUID();
        Instant issued = Instant.parse("2026-10-26T10:00:00Z"), expiry = issued.plusSeconds(3600);
        String token = new JwtMobileTokenClientAdapter(secret).issue(user, device, session, "Mi teléfono", issued, expiry).block();
        SignedJWT jwt = SignedJWT.parse(token);
        assertThat(jwt.verify(new MACVerifier(secret.getBytes(StandardCharsets.UTF_8)))).isTrue();
        var claims = jwt.getJWTClaimsSet();
        assertThat(claims.getSubject()).isEqualTo(user.toString());
        assertThat(claims.getStringClaim("scope")).isEqualTo("mobile");
        assertThat(claims.getStringClaim("device_id")).isEqualTo(device.toString());
        assertThat(claims.getStringClaim("session_id")).isEqualTo(session.toString());
        assertThat(claims.getStringClaim("device_name")).isEqualTo("Mi teléfono");
        assertThat(claims.getIssueTime()).isEqualTo(Date.from(issued));
        assertThat(claims.getExpirationTime()).isEqualTo(Date.from(expiry));
    }
}
