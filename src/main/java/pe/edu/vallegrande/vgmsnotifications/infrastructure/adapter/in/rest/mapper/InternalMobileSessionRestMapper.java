package pe.edu.vallegrande.vgmsnotifications.infrastructure.adapter.in.rest.mapper;

import pe.edu.vallegrande.vgmsnotifications.domain.model.result.MobileSessionIdentity;
import pe.edu.vallegrande.vgmsnotifications.infrastructure.adapter.in.rest.dto.response.MobileSessionIdentityResponse;

public final class InternalMobileSessionRestMapper {
    private InternalMobileSessionRestMapper() { }
    public static MobileSessionIdentityResponse toResponse(MobileSessionIdentity value) {
        return new MobileSessionIdentityResponse(value.userId(), value.tenantId(), value.sessionId(),
                value.deviceId(), value.issuedAt(), value.expiresAt(), value.role());
    }
}
