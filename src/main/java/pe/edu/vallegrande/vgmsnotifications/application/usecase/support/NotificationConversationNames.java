package pe.edu.vallegrande.vgmsnotifications.application.usecase.support;

import pe.edu.vallegrande.vgmsnotifications.domain.exception.DependencyFailureException;
import pe.edu.vallegrande.vgmsnotifications.domain.exception.DependencyUnavailableException;

/**
 * Regla para los nombres visibles que se piden a vg-ms-user: solo una falla
 * de esa dependencia permite usar un nombre genérico; cualquier otro error
 * se propaga (CODE6-14).
 */
public final class NotificationConversationNames {

    private NotificationConversationNames() { }

    public static boolean isDependencyFailure(Throwable error) {
        return error instanceof DependencyFailureException || error instanceof DependencyUnavailableException;
    }
}
