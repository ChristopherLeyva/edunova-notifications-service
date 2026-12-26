package pe.edu.vallegrande.vgmsnotifications.infrastructure.adapter.out.client.security;

import java.time.Instant;
import java.util.Optional;
import java.util.UUID;
import org.springframework.beans.factory.annotation.Value;
import pe.edu.vallegrande.vgmsnotifications.domain.vo.DemoParentAccess;
import org.springframework.stereotype.Service;
import reactor.core.publisher.Mono;
import pe.edu.vallegrande.vgmsnotifications.domain.port.out.MobileTokenClientPort;
import pe.edu.vallegrande.vgmsnotifications.domain.port.out.MobileTokenPolicyClientPort;
import pe.edu.vallegrande.vgmsnotifications.domain.port.out.MobileAccessProofClientPort;

@Service
public class MobileCredentialsClientAdapter implements pe.edu.vallegrande.vgmsnotifications.domain.port.out.MobileCredentialsClientPort {
    private final MobileTokenClientPort tokens;
    private final MobileTokenPolicyClientPort policy;
    private final MobileAccessProofClientPort proofs;
    private String demoNationalId = "";
    private String demoPhone = "";

    public MobileCredentialsClientAdapter(MobileTokenClientPort tokens, MobileTokenPolicyClientPort policy, MobileAccessProofClientPort proofs) {
        this.tokens = tokens;
        this.policy = policy;
        this.proofs = proofs;
    }

    @Value("${mobile.demo.national-id:}")
    public void setDemoNationalId(String value) { demoNationalId = value == null ? "" : value.trim(); }

    @Value("${mobile.demo.phone:}")
    public void setDemoPhone(String value) { demoPhone = value == null ? "" : value.trim(); }

    @Override
    public Optional<DemoParentAccess> demoParentAccess() {
        return DemoParentAccess.isValid(demoNationalId, demoPhone)
                ? Optional.of(new DemoParentAccess(demoNationalId, demoPhone)) : Optional.empty();
    }

    public long accessExpMinutes() { return policy.accessExpMinutes(); }
    public long refreshTokenExpHours() { return policy.refreshTokenExpHours(); }
    public long accessTokenExpMs() { return policy.accessTokenExpMs(); }
    public String issueProof(UUID requestId, UUID userId, String deviceId) { return proofs.issue(requestId, userId, deviceId); }
    public boolean matchesProof(String proof, UUID requestId, UUID userId, String deviceId) {
        return proofs.matches(proof, requestId, userId, deviceId);
    }
    public Mono<String> issueToken(UUID userId, UUID deviceId, UUID sessionId, String deviceName, Instant issuedAt, Instant expiresAt) {
        return tokens.issue(userId, deviceId, sessionId, deviceName, issuedAt, expiresAt);
    }
}
