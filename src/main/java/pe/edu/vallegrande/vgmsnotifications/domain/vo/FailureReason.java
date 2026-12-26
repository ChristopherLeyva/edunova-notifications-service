package pe.edu.vallegrande.vgmsnotifications.domain.vo;

/** Motivo de negocio: su traducción a HTTP pertenece al adaptador REST. */
public enum FailureReason {
    INVALID_INPUT, UNAUTHENTICATED, ACCESS_DENIED, NOT_FOUND, CONFLICT,
    DEPENDENCY_FAILURE, DEPENDENCY_UNAVAILABLE, UNEXPECTED_FAILURE,
    INVALID_NOTIFICATION, ACCESS_REQUEST_REJECTED, DEVICE_NOT_REGISTERED, SESSION_EXPIRED
}
