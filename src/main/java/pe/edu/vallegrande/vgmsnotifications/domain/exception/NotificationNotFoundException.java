package pe.edu.vallegrande.vgmsnotifications.domain.exception;

public class NotificationNotFoundException extends RuntimeException {
    public NotificationNotFoundException(String id) {
        super("Notificación no encontrada: " + id);
    }
}
