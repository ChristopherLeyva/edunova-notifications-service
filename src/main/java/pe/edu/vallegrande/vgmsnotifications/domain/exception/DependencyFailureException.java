package pe.edu.vallegrande.vgmsnotifications.domain.exception;

public class DependencyFailureException extends RuntimeException {
    public DependencyFailureException(String message) { super(message); }
    public DependencyFailureException(String message, Throwable cause) { super(message, cause); }
}
