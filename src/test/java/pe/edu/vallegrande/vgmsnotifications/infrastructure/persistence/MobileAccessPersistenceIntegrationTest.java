package pe.edu.vallegrande.vgmsnotifications.infrastructure.persistence;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.LocalDateTime;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import pe.edu.vallegrande.vgmsnotifications.domain.port.out.MobileAccessRequestRepositoryPort;
import pe.edu.vallegrande.vgmsnotifications.domain.port.out.MobileDeviceRepositoryPort;
import pe.edu.vallegrande.vgmsnotifications.domain.port.out.MobileSessionRepositoryPort;
import pe.edu.vallegrande.vgmsnotifications.domain.model.MobileAccess;
import pe.edu.vallegrande.vgmsnotifications.domain.model.MobileDevice;
import pe.edu.vallegrande.vgmsnotifications.domain.model.MobileSession;
import reactor.test.StepVerifier;

@TestDatabaseAvailable
class MobileAccessPersistenceIntegrationTest extends IntegrationTest {
    @Autowired MobileAccessRequestRepositoryPort requests;
    @Autowired MobileDeviceRepositoryPort devices;
    @Autowired MobileSessionRepositoryPort sessions;

    @Test
    void createsAndUpdatesRequestWithSameUuid() {
        var request = new MobileAccess(UUID.randomUUID(), "79999901", "999111222", "Prueba", "Ciclo",
                UUID.randomUUID().toString(), "Dispositivo de prueba", "android", LocalDateTime.now(java.time.ZoneId.of("America/Lima")).plusMinutes(5));
        var saved = requests.save(request).block();
        assertThat(saved.getId()).isEqualTo(request.getId());
        assertThat(saved.isNew()).isFalse();
        saved.approve(UUID.randomUUID());
        StepVerifier.create(requests.save(saved))
                .assertNext(updated -> {
                    assertThat(updated.getId()).isEqualTo(request.getId());
                    assertThat(updated.getStatus()).isEqualTo("APPROVED");
                }).verifyComplete();
        db.sql("DELETE FROM mobile_access_requests WHERE id=:id").bind("id", request.getId()).then().block();
    }

    @Test
    void concurrentRedemptionsConsumeAnApprovalOnce() {
        var request = new MobileAccess(UUID.randomUUID(), "79999901", "999111222", "Prueba", "Ciclo",
                UUID.randomUUID().toString(), "Dispositivo de prueba", "android", LocalDateTime.now(java.time.ZoneId.of("America/Lima")).plusMinutes(5));
        request.approve(UUID.randomUUID());
        requests.save(request).block();

        var results = reactor.core.publisher.Mono.zip(
                requests.consumeApproved(request.getId()), requests.consumeApproved(request.getId())).block();
        assertThat(java.util.List.of(results.getT1(), results.getT2())).containsExactlyInAnyOrder(true, false);
        assertThat(requests.findById(request.getId()).block().isExpired()).isTrue();
    }

    @Test
    void deviceAndSessionKeepTheirIdentityAcrossMappings() {
        var device = new MobileDevice(UUID.randomUUID(), "Prueba", UUID.randomUUID().toString(), "android", null);
        var savedDevice = devices.save(device).block();
        assertThat(savedDevice.getId()).isEqualTo(device.getId());
        assertThat(savedDevice.isNew()).isFalse();
        var session = new MobileSession(device.getUserId(), device.getId(), UUID.randomUUID().toString(),
                LocalDateTime.now(java.time.ZoneId.of("America/Lima")).plusDays(1), null, null);
        var savedSession = sessions.save(session).block();
        assertThat(savedSession.getId()).isEqualTo(session.getId());
        assertThat(savedSession.isNew()).isFalse();
        assertThat(savedSession.isActive()).isTrue();
        savedSession.close();
        StepVerifier.create(sessions.save(savedSession)).assertNext(updated ->
                assertThat(updated.isActive()).isFalse()).verifyComplete();
        db.sql("DELETE FROM mobile_sessions WHERE id=:id").bind("id", session.getId()).then().block();
        db.sql("DELETE FROM mobile_devices WHERE id=:id").bind("id", device.getId()).then().block();
    }
}
