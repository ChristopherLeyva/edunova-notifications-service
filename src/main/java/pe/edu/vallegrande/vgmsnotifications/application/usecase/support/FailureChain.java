package pe.edu.vallegrande.vgmsnotifications.application.usecase.support;

/**
 * Une el error de una acción compensatoria (registrar el resultado, revertir
 * un cambio) al error original de la operación (CODE6-14): el original se
 * propaga intacto, con su tipo y código HTTP, y el secundario viaja como
 * {@link Throwable#addSuppressed(Throwable) suprimido} en lugar de perderse.
 */
public final class FailureChain {

    private FailureChain() { }

    public static Throwable withSecondary(Throwable primary, Throwable secondary) {
        if (secondary != null && secondary != primary) {
            primary.addSuppressed(secondary);
        }
        return primary;
    }
}
