package pe.edu.vallegrande.vgmsnotifications.infrastructure.persistence;

import java.io.IOException;
import java.net.Socket;
import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;
import org.junit.jupiter.api.extension.ConditionEvaluationResult;
import org.junit.jupiter.api.extension.ExecutionCondition;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.api.extension.ExtensionContext;

/**
 * Omite (no falla) las pruebas de integracion cuando no hay base de datos de pruebas:
 * o la variable IT_R2DBC_URL, o Docker para Testcontainers.
 */
@Retention(RetentionPolicy.RUNTIME)
@Target({ElementType.TYPE, ElementType.METHOD})
@ExtendWith(TestDatabaseAvailable.Condition.class)
public @interface TestDatabaseAvailable {

    class Condition implements ExecutionCondition {

        @Override
        public ConditionEvaluationResult evaluateExecutionCondition(ExtensionContext context) {
            String url = System.getenv("IT_R2DBC_URL");
            if (url != null && !url.isBlank()) {
                return ConditionEvaluationResult.enabled("Base de pruebas por IT_R2DBC_URL");
            }
            if (dockerAvailable()) {
                return ConditionEvaluationResult.enabled("Docker disponible para Testcontainers");
            }
            return ConditionEvaluationResult.disabled(
                    "Sin IT_R2DBC_URL y sin Docker: pruebas de integracion omitidas");
        }

        private boolean dockerAvailable() {
            String host = System.getenv("DOCKER_HOST");
            if (host == null || host.isBlank()) {
                return isListening("localhost", 2375) || isListening("localhost", 2376);
            }
            String[] segments = host.replaceFirst("^tcp://", "").split(":");
            return segments.length == 2 && isListening(segments[0], Integer.parseInt(segments[1]));
        }

        private boolean isListening(String host, int port) {
            try (Socket socket = new Socket()) {
                socket.connect(new java.net.InetSocketAddress(host, port), 400);
                return true;
            } catch (IOException e) {
                return false;
            }
        }
    }
}
