package pe.edu.vallegrande.vgmsnotifications.infrastructure.persistence;

import org.junit.jupiter.api.Test;
import reactor.test.StepVerifier;

class ZonedDatabaseIntegrationTest extends IntegrationTest {
    @Test void pooledConnectionsUseTheDeclaredSchoolZone() {
        StepVerifier.create(db.sql("SHOW TIME ZONE").map(row -> row.get(0, String.class)).one())
                .expectNext("America/Lima").verifyComplete();
        StepVerifier.create(db.sql("SELECT CAST($1 AS TIMESTAMPTZ) = TIMESTAMPTZ '2026-01-01 05:00:00+00' AS same_instant")
                .bind(0, java.time.LocalDateTime.of(2026, 1, 1, 0, 0))
                .map(row -> row.get("same_instant", Boolean.class)).one())
                .expectNext(true).verifyComplete();
    }
}
