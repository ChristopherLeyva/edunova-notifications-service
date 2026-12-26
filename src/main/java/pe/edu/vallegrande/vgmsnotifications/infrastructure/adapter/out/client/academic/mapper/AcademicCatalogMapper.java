package pe.edu.vallegrande.vgmsnotifications.infrastructure.adapter.out.client.academic.mapper;

import pe.edu.vallegrande.vgmsnotifications.domain.vo.*;
import pe.edu.vallegrande.vgmsnotifications.infrastructure.adapter.out.client.academic.dto.AcademicCatalogResponse;

public final class AcademicCatalogMapper {
    private AcademicCatalogMapper() { }
    public static AcademicCatalog toDomain(AcademicCatalogResponse value) {
        return new AcademicCatalog(value.tenantId(),
                value.years().stream().map(year -> new AcademicPeriod(year.id(), year.name(), year.startDate(),
                        year.endDate(), Boolean.TRUE.equals(year.active()))).toList(),
                value.grades().stream().map(grade -> new AcademicGrade(grade.id(), grade.academicYearId(),
                        grade.name(), Boolean.TRUE.equals(grade.active()))).toList(),
                value.sections().stream().map(section -> new AcademicSection(section.id(), section.gradeId(),
                        section.name(), Boolean.TRUE.equals(section.active()))).toList());
    }
}
