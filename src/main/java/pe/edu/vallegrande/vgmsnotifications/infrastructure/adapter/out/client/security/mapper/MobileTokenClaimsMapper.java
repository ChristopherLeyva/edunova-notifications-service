package pe.edu.vallegrande.vgmsnotifications.infrastructure.adapter.out.client.security.mapper;

import com.nimbusds.jwt.JWTClaimsSet;
import java.util.Date;
import pe.edu.vallegrande.vgmsnotifications.infrastructure.adapter.out.client.security.dto.MobileTokenClaims;

/** Maps the mobile session to the signed JWT claim names consumed by the gateway. */
public final class MobileTokenClaimsMapper {
    private MobileTokenClaimsMapper() { }

    public static JWTClaimsSet toJwtClaims(MobileTokenClaims value) {
        return new JWTClaimsSet.Builder().subject(value.userId().toString()).claim("scope", "mobile")
                .claim("device_id", value.deviceId().toString()).claim("session_id", value.sessionId().toString())
                .claim("device_name", value.deviceName()).issueTime(Date.from(value.issuedAt()))
                .expirationTime(Date.from(value.expiresAt())).build();
    }
}
