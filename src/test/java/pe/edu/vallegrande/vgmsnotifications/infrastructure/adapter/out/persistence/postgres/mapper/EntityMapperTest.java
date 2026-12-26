package pe.edu.vallegrande.vgmsnotifications.infrastructure.adapter.out.persistence.postgres.mapper;

import org.junit.jupiter.api.Test;
import pe.edu.vallegrande.vgmsnotifications.domain.model.BroadcastMessage;
import pe.edu.vallegrande.vgmsnotifications.domain.model.MobileAccess;
import pe.edu.vallegrande.vgmsnotifications.domain.model.MobileDevice;
import pe.edu.vallegrande.vgmsnotifications.domain.model.MobileSession;
import pe.edu.vallegrande.vgmsnotifications.domain.model.NotificationHistory;
import pe.edu.vallegrande.vgmsnotifications.domain.model.NotificationInbox;
import pe.edu.vallegrande.vgmsnotifications.domain.model.NotificationQueue;

import java.time.LocalDateTime;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;

class EntityMapperTest {

    @Test
    void mobileAccessRoundTripPreservesIdentityAndDoesNotTreatLoadedRowsAsNew() {
        UUID parent = UUID.randomUUID();
        MobileAccess request = new MobileAccess(parent, "12345678", "999999999", "Ana", "Pérez",
                "phone-1", "Android", "android", LocalDateTime.now(java.time.ZoneId.of("America/Lima")).plusMinutes(5));

        var entity = EntityMapper.toEntity(request);
        assertThat(entity.getId()).isEqualTo(request.getId());
        assertThat(entity.getNationalId()).isEqualTo("12345678");
        assertThat(entity.isNew()).isTrue();
        var loaded = EntityMapper.toDomain(entity);
        assertThat(loaded.getUserId()).isEqualTo(parent);
        assertThat(loaded.getDeviceId()).isEqualTo("phone-1");
        assertThat(loaded.isNew()).isFalse();
    }

    @Test
    void deviceAndSessionRoundTripsPreserveTheParentDeviceRelationship() {
        UUID parent = UUID.randomUUID();
        MobileDevice device = new MobileDevice(parent, "Pixel", "device-1", "android", "127.0.0.1");
        device.setPushToken("push-token");
        var deviceEntity = EntityMapper.toEntity(device);
        var loadedDevice = EntityMapper.toDomain(deviceEntity);
        assertThat(loadedDevice.getId()).isEqualTo(device.getId());
        assertThat(loadedDevice.getPushToken()).isEqualTo("push-token");
        assertThat(loadedDevice.isNew()).isFalse();

        MobileSession session = new MobileSession(parent, device.getId(), "refresh",
                LocalDateTime.now(java.time.ZoneId.of("America/Lima")).plusHours(2), "127.0.0.1", "mobile");
        var sessionEntity = EntityMapper.toEntity(session);
        var loadedSession = EntityMapper.toDomain(sessionEntity);
        assertThat(loadedSession.getDeviceId()).isEqualTo(device.getId());
        assertThat(loadedSession.getRefreshToken()).isEqualTo("refresh");
        assertThat(loadedSession.isNew()).isFalse();
    }

    @Test
    void inboxAndHistoryRoundTripsKeepTenantAndAcknowledgment() {
        UUID school = UUID.randomUUID();
        NotificationInbox inbox = NotificationInbox.create(java.util.UUID.randomUUID(), null, null);
        inbox.setId(UUID.randomUUID());
        inbox.setTenantId(school);
        inbox.setTitle("Absence");
        inbox.setNotificationType("absence");
        inbox.acknowledge(null);
        var loadedInbox = EntityMapper.toDomain(EntityMapper.toEntity(inbox));
        assertThat(loadedInbox.getTenantId()).isEqualTo(school);
        assertThat(loadedInbox.getNotificationType()).isEqualTo("absence");
        assertThat(loadedInbox.getIsAcknowledged()).isTrue();

        NotificationHistory history = new NotificationHistory();
        history.setId(UUID.randomUUID());
        history.setTenantId(school);
        history.setNotificationType("absence");
        history.recordChannelOutcome(pe.edu.vallegrande.vgmsnotifications.domain.model.DeliveryStatus.SENT);
        var loadedHistory = EntityMapper.toDomain(EntityMapper.toEntity(history));
        assertThat(loadedHistory.getTenantId()).isEqualTo(school);
        assertThat(loadedHistory.getChannelStatus()).isEqualTo("SENT");
    }

    @Test
    void queueAndBroadcastRoundTripsKeepRoutingFields() {
        UUID school = UUID.randomUUID();
        NotificationQueue queue = new NotificationQueue(UUID.randomUUID(), "push", "absence", "high", "Alert", "Body");
        queue.setTenantId(school);
        var loadedQueue = EntityMapper.toDomain(EntityMapper.toEntity(queue));
        assertThat(loadedQueue.getTenantId()).isEqualTo(school);
        assertThat(loadedQueue.getNotificationType()).isEqualTo("absence");
        assertThat(loadedQueue.getStatus()).isEqualTo("PENDING");

        BroadcastMessage broadcast = BroadcastMessage.create(java.util.UUID.randomUUID(), "DIRECTOR", "CUSTOM", "general", 0,
                java.util.UUID.randomUUID(), java.time.LocalDateTime.now());
        broadcast.setId(UUID.randomUUID());
        broadcast.setTenantId(school);
        broadcast.setRecipientCount(15);
        var loadedBroadcast = EntityMapper.toDomain(EntityMapper.toEntity(broadcast));
        assertThat(loadedBroadcast.getTenantId()).isEqualTo(school);
        assertThat(loadedBroadcast.getRecipientCount()).isEqualTo(15);
    }
}
