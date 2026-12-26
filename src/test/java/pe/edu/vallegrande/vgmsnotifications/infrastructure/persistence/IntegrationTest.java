package pe.edu.vallegrande.vgmsnotifications.infrastructure.persistence;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.r2dbc.core.DatabaseClient;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.testcontainers.containers.PostgreSQLContainer;
import pe.edu.vallegrande.vgmsnotifications.domain.port.out.EnrollmentClientPort;
import pe.edu.vallegrande.vgmsnotifications.domain.port.out.UserClientPort;
import pe.edu.vallegrande.vgmsnotifications.infrastructure.security.TestSecurityConfig;
import reactor.core.publisher.Mono;

/**
 * Base de las pruebas de integración contra PostgreSQL real.
 *
 * <p>Si está definida {@code IT_R2DBC_URL} se conecta a esa base y no hace falta
 * Docker; si no, arranca un contenedor como hasta ahora.
 *
 * <p>El motivo de este rodeo es concreto: estas pruebas son las únicas que
 * ejercitan de verdad los adaptadores de persistencia, y durante mucho tiempo no
 * llegaron a ejecutarse porque exigían Docker. Por eso convivieron en producción
 * fallos de bindNull, de tipos de columna y de UPDATE incompleto sin que nada los
 * delatara. Con la variable de entorno se ejecutan en local sin Docker.
 */
@TestDatabaseAvailable
@SpringBootTest
@ActiveProfiles("test")
@Import(TestSecurityConfig.class)
public abstract class IntegrationTest {

    private static final String IT_URL = System.getenv("IT_R2DBC_URL");

    @DynamicPropertySource
    static void configureProperties(DynamicPropertyRegistry registry) {
        if (IT_URL != null && !IT_URL.isBlank()) {
            registry.add("spring.r2dbc.url", () -> IT_URL);
            registry.add("spring.r2dbc.username", () -> envOrDefault("IT_R2DBC_USERNAME", "postgres"));
            registry.add("spring.r2dbc.password", () -> envOrDefault("IT_R2DBC_PASSWORD", "postgres"));
            return;
        }
        PostgreSQLContainer<?> postgres = new PostgreSQLContainer<>("postgres:16-alpine")
                .withDatabaseName("notifications_test")
                .withUsername("test")
                .withPassword("test");
        postgres.start();
        registry.add("spring.r2dbc.url", () ->
                "r2dbc:postgresql://" + postgres.getHost() + ":" + postgres.getFirstMappedPort() + "/notifications_test");
        registry.add("spring.r2dbc.username", postgres::getUsername);
        registry.add("spring.r2dbc.password", postgres::getPassword);
    }

    private static String envOrDefault(String name, String fallback) {
        String value = System.getenv(name);
        return value == null || value.isBlank() ? fallback : value;
    }

    @Autowired
    protected DatabaseClient db;

    @MockitoBean
    protected UserClientPort userClient;

    @MockitoBean
    protected EnrollmentClientPort enrollmentClient;

    protected Mono<Long> count(String table) {
        return db.sql("SELECT COUNT(*) FROM " + table)
                .map(row -> row.get(0, Long.class)).one();
    }
}
