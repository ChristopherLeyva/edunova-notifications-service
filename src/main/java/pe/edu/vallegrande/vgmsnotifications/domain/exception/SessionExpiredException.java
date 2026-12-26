package pe.edu.vallegrande.vgmsnotifications.domain.exception;

public class SessionExpiredException extends RuntimeException {
    public SessionExpiredException(String message) { super(message); }
}
