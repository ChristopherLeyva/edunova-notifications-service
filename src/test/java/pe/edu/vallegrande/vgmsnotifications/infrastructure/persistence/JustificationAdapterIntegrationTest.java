package pe.edu.vallegrande.vgmsnotifications.infrastructure.persistence;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import pe.edu.vallegrande.vgmsnotifications.domain.model.Justification;
import pe.edu.vallegrande.vgmsnotifications.infrastructure.adapter.out.persistence.postgres.JustificationPersistenceAdapter;
import reactor.test.StepVerifier;

class JustificationAdapterIntegrationTest extends IntegrationTest {
    @Test
    void queueKeepsRenderedNoticeAndTenantWhenStatusChanges() {
        var springRepository = org.mockito.Mockito.mock(pe.edu.vallegrande.vgmsnotifications.infrastructure.adapter.out.persistence.postgres.repository.NotificationQueueRepository.class);
        var repository = new pe.edu.vallegrande.vgmsnotifications.infrastructure.adapter.out.persistence.postgres.NotificationQueuePersistenceAdapter(springRepository, db);
        var queue = new pe.edu.vallegrande.vgmsnotifications.domain.model.NotificationQueue(UUID.randomUUID(),
                "ambos", "general", "normal", "Aviso de prueba", "Contenido que debe llegar a EDUCOM");
        queue.setTenantId(UUID.randomUUID());
        try {
            var saved = repository.save(queue).block();
            assertThat(saved.getRenderedTitle()).isEqualTo(queue.getRenderedTitle());
            assertThat(saved.getRenderedBody()).isEqualTo(queue.getRenderedBody());
            assertThat(saved.getTenantId()).isEqualTo(queue.getTenantId());
            saved.markSent(java.time.LocalDateTime.now(java.time.ZoneId.of("America/Lima")));
            var updated = repository.save(saved).block();
            assertThat(updated.getRenderedBody()).isEqualTo(queue.getRenderedBody());
            assertThat(updated.getTenantId()).isEqualTo(queue.getTenantId());
        } finally {
            db.sql("DELETE FROM notification_queue WHERE id=:id").bind("id", queue.getId()).then().block();
        }
    }

    @Test
    void approvalBindsNullRejectionAndOnlyClaimsPendingOnce() {
        var repository = new JustificationPersistenceAdapter(db);
        Justification request = pe.edu.vallegrande.vgmsnotifications.support.DomainFixtures.justification();
        request.setId(UUID.randomUUID());
        request.setAttendanceId(Math.abs(UUID.randomUUID().getMostSignificantBits()));
        request.setParentId(UUID.randomUUID());
        request.setStudentId(UUID.randomUUID());
        request.setTenantId(UUID.randomUUID());
        request.setAbsenceDate(LocalDate.now());
        request.setNote("Prueba integración");
        request.setEvidenceUrl("https://example.test/evidencia.pdf");
        request.setStatus("PENDIENTE");
        request.setCreatedAt(LocalDateTime.now(java.time.ZoneId.of("America/Lima")));
        request.setUpdatedAt(LocalDateTime.now(java.time.ZoneId.of("America/Lima")));
        try {
            repository.save(request).block();
            request.setStatus("APROBADA");
            request.setApprovedBy(UUID.randomUUID());
            request.setApprovedAt(LocalDateTime.now(java.time.ZoneId.of("America/Lima")));
            StepVerifier.create(repository.updateStatus(request).contextWrite(context -> context.put(
                    pe.edu.vallegrande.vgmsnotifications.infrastructure.security.RequestTenant.KEY, request.getTenantId()))).assertNext(saved -> {
                assertThat(saved.getStatus()).isEqualTo("APROBADA");
                assertThat(saved.getRejectionReason()).isNull();
                assertThat(saved.getApprovedBy()).isEqualTo(request.getApprovedBy());
            }).verifyComplete();
            StepVerifier.create(repository.updateStatus(request).contextWrite(context -> context.put(
                    pe.edu.vallegrande.vgmsnotifications.infrastructure.security.RequestTenant.KEY, request.getTenantId()))).verifyComplete();
            repository.revertApproval(request.getId()).contextWrite(context -> context.put(
                    pe.edu.vallegrande.vgmsnotifications.infrastructure.security.RequestTenant.KEY, request.getTenantId())).block();
            request.setStatus("RECHAZADA");
            request.setRejectionReason("Evidencia insuficiente");
            StepVerifier.create(repository.updateStatus(request).contextWrite(context -> context.put(
                    pe.edu.vallegrande.vgmsnotifications.infrastructure.security.RequestTenant.KEY, request.getTenantId()))).assertNext(saved ->
                    assertThat(saved.getRejectionReason()).isEqualTo("Evidencia insuficiente")).verifyComplete();
        } finally {
            db.sql("DELETE FROM justification_requests WHERE id=:id").bind("id", request.getId()).then().block();
        }
    }
    @Test
    void twoInstitutionsCannotLoadOrMutateEachOthersJustifications() {
        var repository = new JustificationPersistenceAdapter(db);
        UUID schoolA = UUID.randomUUID(), schoolB = UUID.randomUUID(), parent = UUID.randomUUID();
        Long attendance = Math.abs(UUID.randomUUID().getMostSignificantBits());
        Justification a = fixture(schoolA, parent, attendance);
        Justification b = fixture(schoolB, parent, attendance);
        repository.save(a).block();
        repository.save(b).block();
        String key = pe.edu.vallegrande.vgmsnotifications.infrastructure.security.RequestTenant.KEY;
        assertThat(repository.findById(b.getId()).contextWrite(context -> context.put(key, schoolA)).block()).isNull();
        assertThat(repository.findByParentId(parent).contextWrite(context -> context.put(key, schoolA))
                .map(Justification::getId).collectList().block()).containsExactly(a.getId());
        assertThat(repository.findPendingByAttendanceId(attendance).contextWrite(context -> context.put(key, schoolB))
                .block().getId()).isEqualTo(b.getId());
        a.setStatus("APROBADA");
        assertThat(repository.updateStatus(a).contextWrite(context -> context.put(key, schoolB)).block()).isNull();
        assertThat(repository.findById(a.getId()).contextWrite(context -> context.put(key, schoolA))
                .block().getStatus()).isEqualTo("PENDIENTE");
        assertThat(repository.updateStatus(a).contextWrite(context -> context.put(key, schoolA))
                .block().getStatus()).isEqualTo("APROBADA");
        assertThat(repository.revertApproval(a.getId()).contextWrite(context -> context.put(key, schoolB)).block()).isNull();
        assertThat(repository.findById(a.getId()).contextWrite(context -> context.put(key, schoolA))
                .block().getStatus()).isEqualTo("APROBADA");
        StepVerifier.create(repository.findPending(null)).expectError(
                org.springframework.security.access.AccessDeniedException.class).verify();
    }

    private Justification fixture(UUID school, UUID parent, Long attendance) {
        var value = pe.edu.vallegrande.vgmsnotifications.support.DomainFixtures.justification();
        value.setId(UUID.randomUUID());
        value.setAttendanceId(attendance);
        value.setParentId(parent);
        value.setStudentId(UUID.randomUUID());
        value.setTenantId(school);
        value.setAbsenceDate(LocalDate.now());
        value.setNote("Institution-scoped fixture");
        value.setEvidenceUrl("https://school.example/evidence.pdf");
        value.setStatus("PENDIENTE");
        value.setCreatedAt(LocalDateTime.now(java.time.ZoneId.of("America/Lima")));
        value.setUpdatedAt(LocalDateTime.now(java.time.ZoneId.of("America/Lima")));
        return value;
    }
}
