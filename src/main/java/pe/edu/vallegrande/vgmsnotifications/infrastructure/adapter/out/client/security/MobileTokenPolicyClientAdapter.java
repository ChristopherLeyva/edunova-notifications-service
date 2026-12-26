package pe.edu.vallegrande.vgmsnotifications.infrastructure.adapter.out.client.security;

import pe.edu.vallegrande.vgmsnotifications.domain.port.out.MobileTokenPolicyClientPort;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

@Component
public class MobileTokenPolicyClientAdapter implements MobileTokenPolicyClientPort {

    private final long accessTokenExpMs;
    private final long refreshTokenExpHours;
    private final long accessExpMinutes;

    public MobileTokenPolicyClientAdapter(
            @Value("${mobile.auth.access-token-exp-ms:3600000}") long accessTokenExpMs,
            @Value("${mobile.auth.refresh-token-exp-hours:720}") long refreshTokenExpHours,
            @Value("${mobile.auth.access-exp-minutes:5}") long accessExpMinutes) {
        this.accessTokenExpMs = accessTokenExpMs;
        this.refreshTokenExpHours = refreshTokenExpHours;
        this.accessExpMinutes = accessExpMinutes;
    }

    @Override
    public long accessTokenExpMs() {
        return accessTokenExpMs;
    }

    @Override
    public long refreshTokenExpHours() {
        return refreshTokenExpHours;
    }

    @Override
    public long accessExpMinutes() {
        return accessExpMinutes;
    }
}
