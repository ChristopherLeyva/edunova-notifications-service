package pe.edu.vallegrande.vgmsnotifications.infrastructure.adapter.in.rest.dto.response;

import java.util.UUID;

public record EngagementStatsResponse(long totalSent, long totalRead, long readRate,
        String period, UUID tenantId, String from, String to) {
}
