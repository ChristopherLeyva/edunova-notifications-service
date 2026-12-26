package pe.edu.vallegrande.vgmsnotifications.domain.vo;

import java.util.UUID;

public record StudentEnrollmentContext(UUID studentId, UUID tenantId, Integer academicYearId,
        Integer gradeId, Integer sectionId, boolean active) { }
