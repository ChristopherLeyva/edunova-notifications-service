package pe.edu.vallegrande.vgmsnotifications.infrastructure.exception.custom;

/** Technical provider status retained as a cause, never returned as a public error. */
public final class RemoteClientException extends RuntimeException {
    private final int statusCode;

    public RemoteClientException(int statusCode) {
        super("Remote provider returned HTTP " + statusCode);
        this.statusCode = statusCode;
    }

    public int getStatusCode() { return statusCode; }
}
