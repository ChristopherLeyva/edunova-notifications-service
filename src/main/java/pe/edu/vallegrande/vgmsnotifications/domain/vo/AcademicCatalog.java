package pe.edu.vallegrande.vgmsnotifications.domain.vo;

import java.util.List;
import java.util.UUID;

public record AcademicCatalog(UUID tenantId, List<AcademicPeriod> years,
        List<AcademicGrade> grades, List<AcademicSection> sections) { }
