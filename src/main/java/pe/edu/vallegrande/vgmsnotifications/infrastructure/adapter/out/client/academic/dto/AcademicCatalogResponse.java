package pe.edu.vallegrande.vgmsnotifications.infrastructure.adapter.out.client.academic.dto;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import java.util.List;
import java.util.UUID;

@JsonIgnoreProperties(ignoreUnknown = true)
public record AcademicCatalogResponse(UUID tenantId, List<AcademicPeriodResponse> years,
        List<AcademicGradeResponse> grades, List<AcademicSectionResponse> sections) { }
