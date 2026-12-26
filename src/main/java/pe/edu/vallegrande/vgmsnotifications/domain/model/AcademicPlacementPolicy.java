package pe.edu.vallegrande.vgmsnotifications.domain.model;

import pe.edu.vallegrande.vgmsnotifications.domain.vo.PlacementStatus;

import java.time.LocalDate;
import java.util.List;
import java.util.UUID;
import pe.edu.vallegrande.vgmsnotifications.domain.vo.*;

/** Resolves current placement without guessing from IDs, names or row order. */
public final class AcademicPlacementPolicy {
    private AcademicPlacementPolicy() { }

    public static StudentAcademicContext resolve(UUID student, UUID tenant, List<StudentEnrollmentContext> enrollments,
            AcademicCatalog catalog, LocalDate today) {
        if (!tenant.equals(catalog.tenantId())) return StudentAcademicContext.withoutPlacement(PlacementStatus.UNAVAILABLE);
        List<AcademicPeriod> periods = catalog.years().stream()
                .filter(year -> year.id() != null && year.id() > 0 && year.active() && year.startDate() != null && year.endDate() != null
                        && !today.isBefore(year.startDate()) && !today.isAfter(year.endDate())).toList();
        if (periods.isEmpty()) return StudentAcademicContext.withoutPlacement(PlacementStatus.NO_CURRENT_PERIOD);

        List<StudentEnrollmentContext> candidates = enrollments.stream()
                .filter(value -> value.active() && student.equals(value.studentId()) && tenant.equals(value.tenantId())
                        && periods.stream().anyMatch(year -> year.id().equals(value.academicYearId())))
                .distinct().toList();
        if (candidates.isEmpty()) return StudentAcademicContext.withoutPlacement(PlacementStatus.NOT_ENROLLED);
        if (candidates.size() != 1) return StudentAcademicContext.withoutPlacement(PlacementStatus.AMBIGUOUS);
        StudentEnrollmentContext selected = candidates.get(0);
        List<AcademicPeriod> years = periods.stream().filter(year -> year.id().equals(selected.academicYearId())).toList();
        List<AcademicGrade> grades = catalog.grades().stream()
                .filter(grade -> grade.active() && grade.id() != null && grade.id() > 0 && grade.id().equals(selected.gradeId())
                        && selected.academicYearId().equals(grade.academicYearId())).toList();
        List<AcademicSection> sections = catalog.sections().stream()
                .filter(section -> section.active() && section.id() != null && section.id() > 0 && section.id().equals(selected.sectionId())
                        && section.gradeId() != null && section.gradeId().equals(selected.gradeId())).toList();
        if (years.size() != 1 || grades.size() != 1 || sections.size() != 1
                || !named(years.get(0).name()) || !named(grades.get(0).name()) || !named(sections.get(0).name())) {
            return StudentAcademicContext.withoutPlacement(PlacementStatus.UNCONFIRMED);
        }
        return StudentAcademicContext.placed(selected.academicYearId(), years.get(0).name(),
                selected.gradeId(), grades.get(0).name(), selected.sectionId(), sections.get(0).name());
    }

    private static boolean named(String name) { return name != null && !name.isBlank(); }
}
