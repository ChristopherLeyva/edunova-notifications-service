package pe.edu.vallegrande.vgmsnotifications.infrastructure.adapter.in.rest.mapper;

import org.springframework.stereotype.Component;
import pe.edu.vallegrande.vgmsnotifications.domain.model.MobileAccess;
import pe.edu.vallegrande.vgmsnotifications.domain.model.result.MobileSessionTokens;
import pe.edu.vallegrande.vgmsnotifications.domain.model.MobileDevice;
import pe.edu.vallegrande.vgmsnotifications.domain.model.MobileSession;
import pe.edu.vallegrande.vgmsnotifications.infrastructure.adapter.in.rest.dto.response.MobileAccessDetailResponse;
import pe.edu.vallegrande.vgmsnotifications.infrastructure.adapter.in.rest.dto.response.MobileAccessRequestResponse;
import pe.edu.vallegrande.vgmsnotifications.infrastructure.adapter.in.rest.dto.response.MobileAuthTokenResponse;
import pe.edu.vallegrande.vgmsnotifications.infrastructure.adapter.in.rest.dto.response.MobileDeviceResponse;
import pe.edu.vallegrande.vgmsnotifications.infrastructure.adapter.in.rest.dto.response.MobileSessionResponse;

@Component
public class MobileRestMapper {
    public MobileAccessRequestResponse toAccessRequest(MobileAccess request) {
        var response = new MobileAccessRequestResponse(request.getId(), request.getStatus(), request.getExpiresAt());
        response.setRequestProof(request.getRequestProof());
        return response;
    }

    public MobileAccessDetailResponse toAccessDetail(MobileAccess request) {
        return new MobileAccessDetailResponse(request.getId(), request.getUserId(), request.getNationalId(),
                request.getPhoneNumber(), request.getFirstName(), request.getLastName(), request.getStatus(),
                request.getDeviceId(), request.getDeviceName(), request.getPlatform(), request.getCreatedAt(),
                request.getExpiresAt(), request.getDecidedAt(), request.getDecidedBy());
    }

    public MobileAuthTokenResponse toToken(MobileSessionTokens token) {
        return new MobileAuthTokenResponse(token.getAccessToken(), token.getRefreshToken(),
                token.getTokenType(), token.getExpiresIn());
    }

    public MobileSessionResponse toSession(MobileSession session) {
        return new MobileSessionResponse(session.getId(), session.getUserId(), session.getDeviceId(),
                session.getIpAddress(), session.getUserAgent(), session.isActive(),
                session.getLastActivityAt(), session.getExpiresAt(), session.getCreatedAt(),
                session.getClosedAt());
    }

    public MobileDeviceResponse toDevice(MobileDevice device) {
        return new MobileDeviceResponse(device.getId(), device.getUserId(), device.getDeviceName(),
                device.getDeviceId(), device.getPlatform(), device.getPushToken(), device.getIpAddress(),
                device.isTrusted(), device.getFirstSeenAt(), device.getLastSeenAt(), device.getCreatedAt());
    }
}
