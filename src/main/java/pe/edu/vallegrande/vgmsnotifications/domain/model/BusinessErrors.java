package pe.edu.vallegrande.vgmsnotifications.domain.model;

import pe.edu.vallegrande.vgmsnotifications.domain.exception.AccessRequestException;
import pe.edu.vallegrande.vgmsnotifications.domain.exception.BusinessException;
import pe.edu.vallegrande.vgmsnotifications.domain.exception.DeviceNotRegisteredException;
import pe.edu.vallegrande.vgmsnotifications.domain.exception.UnauthenticatedException;
import pe.edu.vallegrande.vgmsnotifications.domain.exception.DependencyFailureException;
import pe.edu.vallegrande.vgmsnotifications.domain.exception.DependencyUnavailableException;
import pe.edu.vallegrande.vgmsnotifications.domain.exception.InvalidNotificationException;
import pe.edu.vallegrande.vgmsnotifications.domain.exception.NotificationNotFoundException;
import pe.edu.vallegrande.vgmsnotifications.domain.exception.SessionExpiredException;
import pe.edu.vallegrande.vgmsnotifications.domain.vo.FailureReason;

/** Pure domain error factory: no HTTP adapter or outbound port is needed. */
public final class BusinessErrors {
    public RuntimeException invalid(String message) { return create(message, FailureReason.INVALID_INPUT); }
    public RuntimeException forbidden(String message) { return create(message, FailureReason.ACCESS_DENIED); }
    public RuntimeException notFound(String message) { return create(message, FailureReason.NOT_FOUND); }
    public RuntimeException conflict(String message) { return create(message, FailureReason.CONFLICT); }
    public RuntimeException invalidNotification(String message) { return create(message, FailureReason.INVALID_NOTIFICATION); }
    public RuntimeException accessRequest(String message) { return create(message, FailureReason.ACCESS_REQUEST_REJECTED); }
    public RuntimeException deviceNotRegistered(String message) { return create(message, FailureReason.DEVICE_NOT_REGISTERED); }
    public RuntimeException sessionExpired(String message) { return create(message, FailureReason.SESSION_EXPIRED); }

    public RuntimeException create(String message, FailureReason reason) {
        return switch (reason) {
            case INVALID_NOTIFICATION -> new InvalidNotificationException(message);
            case ACCESS_REQUEST_REJECTED -> new AccessRequestException(message);
            case DEVICE_NOT_REGISTERED -> new DeviceNotRegisteredException(message);
            case SESSION_EXPIRED -> new SessionExpiredException(message);
            case NOT_FOUND -> new NotificationNotFoundException(message);
            case INVALID_INPUT -> new BusinessException(message);
            case UNAUTHENTICATED -> new UnauthenticatedException(message);
            case ACCESS_DENIED, CONFLICT -> new BusinessException(reason, message);
            case DEPENDENCY_FAILURE -> new DependencyFailureException(message);
            case DEPENDENCY_UNAVAILABLE -> new DependencyUnavailableException(message);
            case UNEXPECTED_FAILURE -> new IllegalStateException(message);
        };
    }
}
