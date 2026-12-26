package pe.edu.vallegrande.vgmsnotifications.domain.model;

import java.time.LocalDate;
import java.util.UUID;

public record EngagementStats(long totalSent, long totalRead, long readRate,
        String period, UUID tenantId, LocalDate from, LocalDate to) {
}
