package pe.edu.vallegrande.vgmsnotifications.infrastructure.persistence;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.LocalDateTime;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import pe.edu.vallegrande.vgmsnotifications.domain.model.NotificationHistory;
import pe.edu.vallegrande.vgmsnotifications.domain.port.out.NotificationHistoryRepositoryPort;
import reactor.test.StepVerifier;

/** Exercises tenant-scoped queries against the current history columns. */
class NotificationHistoryColumnsIntegrationTest extends IntegrationTest {
    @Autowired
    private NotificationHistoryRepositoryPort history;

    @Test
    void englishPropertiesAndDerivedQueriesUseCurrentColumns() {
        UUID id = UUID.randomUUID(), recipientId = UUID.randomUUID(), tenantId = UUID.randomUUID();
        var notification = new NotificationHistory();
        notification.setId(id);
        notification.setRecipientId(recipientId);
        notification.setChannel("web");
        notification.setNotificationType("general");
        notification.setTitle("Contract fixture");
        notification.setBody("Existing SQL columns");
        notification.setTenantId(tenantId);
        notification.markSent(LocalDateTime.now(java.time.ZoneId.of("America/Lima")));
        try {
            StepVerifier.create(history.save(notification)).expectNextCount(1).verifyComplete();
            StepVerifier.create(history.countByTenantIdAndRecipientId(tenantId, recipientId)).expectNext(1L).verifyComplete();
            StepVerifier.create(history.findByTenantIdAndRecipientIdPaginated(tenantId, recipientId, 0, 10))
                    .assertNext(saved -> {
                        assertThat(saved.getRecipientId()).isEqualTo(recipientId);
                        assertThat(saved.getChannel()).isEqualTo("web");
                        assertThat(saved.getNotificationType()).isEqualTo("general");
                    }).verifyComplete();
            StepVerifier.create(db.sql("SELECT recipient_id, channel, notification_type FROM notification_history WHERE id=:id")
                            .bind("id", id).map(row -> row.get("recipient_id", UUID.class)).one())
                    .expectNext(recipientId).verifyComplete();
        } finally {
            db.sql("DELETE FROM notification_history WHERE id=:id").bind("id", id).then().block();
        }
    }
}
