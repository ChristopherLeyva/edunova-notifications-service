package pe.edu.vallegrande.vgmsnotifications.infrastructure.adapter.out.persistence.postgres;

import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.r2dbc.core.DatabaseClient;
import pe.edu.vallegrande.vgmsnotifications.domain.model.NotificationEvent;
import reactor.test.StepVerifier;
import static org.mockito.Mockito.*;

class NotificationEventTenantBoundaryTest {
    @Test
    void insertAndUpdateWithoutValidTenantNeverExecuteSql() {
        var database = mock(DatabaseClient.class);
        var adapter = new NotificationEventPersistenceAdapter(database);
        for (boolean existing : new boolean[]{false, true}) {
            for (UUID tenant : new UUID[]{null, new UUID(0, 0)}) {
                var event = new NotificationEvent();
                if (existing) event.setId(UUID.randomUUID());
                event.setTenantId(tenant);
                StepVerifier.create(adapter.save(event)).expectError(IllegalArgumentException.class).verify();
            }
        }
        verifyNoInteractions(database);
    }
}
