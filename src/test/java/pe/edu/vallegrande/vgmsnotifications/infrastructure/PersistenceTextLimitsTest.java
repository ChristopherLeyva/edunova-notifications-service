package pe.edu.vallegrande.vgmsnotifications.infrastructure;

import org.junit.jupiter.api.Test;
import static org.mockito.Mockito.*;
import pe.edu.vallegrande.vgmsnotifications.domain.model.*;
import pe.edu.vallegrande.vgmsnotifications.domain.exception.InvalidNotificationException;
import pe.edu.vallegrande.vgmsnotifications.infrastructure.adapter.out.persistence.postgres.*;
import pe.edu.vallegrande.vgmsnotifications.infrastructure.adapter.out.persistence.postgres.repository.*;
import org.springframework.r2dbc.core.DatabaseClient;
import reactor.test.StepVerifier;

class PersistenceTextLimitsTest {
    @Test void oversizedRenderedTitleIsRejectedBeforeSql() {
        var database = mock(DatabaseClient.class);
        var repository = mock(NotificationQueueRepository.class);
        var queue = new NotificationQueue(java.util.UUID.randomUUID(), "web", "general", "normal", "titulo", "mensaje");
        queue.setRenderedTitle("x".repeat(501));
        StepVerifier.create(new NotificationQueuePersistenceAdapter(repository, database).save(queue))
                .expectError(InvalidNotificationException.class).verify();
        verifyNoInteractions(database, repository);
    }
    @Test void invalidSenderRolesAreRejectedBeforePersistence() {
        var repository = mock(NotificationBroadcastMessageRepository.class);
        var adapter = new BroadcastMessagePersistenceAdapter(repository);
        for (String role : new String[]{null, " ", "x".repeat(21)}) {
            var message = BroadcastMessage.create(java.util.UUID.randomUUID(), "DIRECTOR", "CUSTOM", "general", 0,
                java.util.UUID.randomUUID(), java.time.LocalDateTime.now());
            message.setSenderRole(role);
            StepVerifier.create(adapter.save(message)).expectError(InvalidNotificationException.class).verify();
        }
        verifyNoInteractions(repository);
    }
}
