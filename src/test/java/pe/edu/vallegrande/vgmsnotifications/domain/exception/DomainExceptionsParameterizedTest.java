package pe.edu.vallegrande.vgmsnotifications.domain.exception;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;

import static org.junit.jupiter.api.Assertions.*;

/**
 * Pruebas parametrizadas para las excepciones de dominio.
 *
 * Verifica que cada excepción:
 * 1. Se pueda crear con un mensaje válido
 * 2. El mensaje se pueda recuperar correctamente
 * 3. Todas extienden RuntimeException
 */
class DomainExceptionsParameterizedTest {

    // ── PRUEBA PARAMETRIZADA 1: NotificationNotFoundException ───────────────
    @ParameterizedTest(name = "NotificationNotFoundException: id=\"{0}\"")
    @CsvSource({
        "123e4567-e89b-12d3-a456-426614174000",
        "notif-001",
        "abc-123"
    })
    @DisplayName("NotificationNotFoundException debe crear mensaje con prefijo")
    void notificationNotFoundExceptionShouldStoreMessage(String id) {
        NotificationNotFoundException ex = new NotificationNotFoundException(id);
        assertTrue(ex.getMessage().contains(id),
            "El mensaje debe contener el id: " + id);
        assertTrue(ex.getMessage().startsWith("Notificación no encontrada"),
            "El mensaje debe empezar con 'Notificación no encontrada'");
    }

    // ── PRUEBA PARAMETRIZADA 2: InvalidNotificationException ────────────────
    @ParameterizedTest(name = "InvalidNotificationException: \"{0}\"")
    @CsvSource({
        "El destinatario es obligatorio",
        "El mensaje no puede estar vacío",
        "Canal no válido: sms"
    })
    @DisplayName("InvalidNotificationException debe crear mensaje con prefijo")
    void invalidNotificationExceptionShouldStoreMessage(String detail) {
        InvalidNotificationException ex = new InvalidNotificationException(detail);
        assertTrue(ex.getMessage().contains(detail),
            "El mensaje debe contener el detalle: " + detail);
        assertTrue(ex.getMessage().startsWith("Notificación inválida"),
            "El mensaje debe empezar con 'Notificación inválida'");
    }

    // ── PRUEBA PARAMETRIZADA 3: AccessRequestException ──────────────────────
    @ParameterizedTest(name = "AccessRequestException: \"{0}\"")
    @CsvSource({
        "La solicitud ha expirado",
        "No registrado como apoderado",
        "La solicitud aún no fue aprobada"
    })
    @DisplayName("AccessRequestException debe almacenar el mensaje correctamente")
    void accessRequestExceptionShouldStoreMessage(String message) {
        AccessRequestException ex = new AccessRequestException(message);
        assertEquals(message, ex.getMessage());
    }

    // ── PRUEBA PARAMETRIZADA 4: SessionExpiredException ─────────────────────
    @ParameterizedTest(name = "SessionExpiredException: \"{0}\"")
    @CsvSource({
        "La sesión ha expirado",
        "Token de sesión inválido",
        "Sesión cerrada por inactividad"
    })
    @DisplayName("SessionExpiredException debe almacenar el mensaje correctamente")
    void sessionExpiredExceptionShouldStoreMessage(String message) {
        SessionExpiredException ex = new SessionExpiredException(message);
        assertEquals(message, ex.getMessage());
    }

    // ── PRUEBA PARAMETRIZADA 5: Todas las excepciones son RuntimeException ──
    @ParameterizedTest(name = "Excepción {0} debe ser RuntimeException")
    @ValueSource(classes = {
        NotificationNotFoundException.class,
        InvalidNotificationException.class,
        AccessRequestException.class,
        SessionExpiredException.class,
        DeviceNotRegisteredException.class
    })
    @DisplayName("Todas las excepciones de dominio deben extender RuntimeException")
    void allExceptionsShouldBeRuntimeException(Class<? extends Exception> exceptionClass) {
        assertTrue(RuntimeException.class.isAssignableFrom(exceptionClass),
            exceptionClass.getSimpleName() + " debe extender RuntimeException");
    }
}
