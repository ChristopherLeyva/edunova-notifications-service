package pe.edu.vallegrande.vgmsnotifications.application.usecase;

import static org.assertj.core.api.Assertions.assertThat;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import pe.edu.vallegrande.vgmsnotifications.domain.model.AcademicPlacementPolicy;
import pe.edu.vallegrande.vgmsnotifications.domain.vo.*;

/** Source regressions prepared for execution in the authorized validation stage. */
class AcademicPlacementPolicyTest {
    private final UUID tenant = UUID.randomUUID(), student = UUID.randomUUID();
    private final LocalDate today = LocalDate.of(2026, 10, 31);
    private final AcademicPeriod period = new AcademicPeriod(1, "2026", today.withDayOfYear(1),
            LocalDate.of(2026, 12, 31), true);
    private final AcademicCatalog catalog = new AcademicCatalog(tenant, List.of(period),
            List.of(new AcademicGrade(2, 1, "Tercero", true)), List.of(new AcademicSection(3, 2, "A", true)));

    private StudentEnrollmentContext enrollment(UUID school, Integer year, Integer section, boolean active) {
        return new StudentEnrollmentContext(student, school, year, 2, section, active);
    }

    @Test
    void usesOnlyActiveEnrollmentInTheDatedCurrentPeriodAndTenant() {
        var selected = enrollment(tenant, 1, 3, true);
        var result = AcademicPlacementPolicy.resolve(student, tenant, List.of(selected, selected,
                enrollment(UUID.randomUUID(), 1, 99, true), enrollment(tenant, 9, 99, true),
                enrollment(tenant, 1, 99, false)), catalog, today);
        assertThat(result.status()).isEqualTo("AVAILABLE");
        assertThat(result.gradeName()).isEqualTo("Tercero");
        assertThat(result.sectionName()).isEqualTo("A");
        assertThat(result.academicYearName()).isEqualTo("2026");
    }

    @Test
    void conflictingActivePlacementsDoNotChooseTheFirstRow() {
        var result = AcademicPlacementPolicy.resolve(student, tenant, List.of(
                enrollment(tenant, 1, 3, true), enrollment(tenant, 1, 4, true)), catalog, today);
        assertThat(result.status()).isEqualTo("AMBIGUOUS");
        assertThat(result.gradeName()).isNull();
        assertThat(result.sectionName()).isNull();
    }

    @Test
    void sectionOfAnotherGradeIsNotPresentedAsConfirmed() {
        var inconsistent = new AcademicCatalog(tenant, List.of(period), catalog.grades(),
                List.of(new AcademicSection(3, 999, "A", true)));
        var result = AcademicPlacementPolicy.resolve(student, tenant,
                List.of(enrollment(tenant, 1, 3, true)), inconsistent, today);
        assertThat(result.status()).isEqualTo("UNCONFIRMED");
        assertThat(result.sectionName()).isNull();
    }

    @Test
    void pastPeriodDoesNotBecomeCurrentBecauseItsFlagIsActive() {
        var result = AcademicPlacementPolicy.resolve(student, tenant,
                List.of(enrollment(tenant, 1, 3, true)), catalog, LocalDate.of(2027, 1, 1));
        assertThat(result.status()).isEqualTo("NO_CURRENT_PERIOD");
    }

    @Test
    void emptyValidEnrollmentListIsDifferentFromUnavailableProvider() {
        assertThat(AcademicPlacementPolicy.resolve(student, tenant, List.of(), catalog, today).status())
                .isEqualTo("NOT_ENROLLED");
    }

    @Test
    void foreignCatalogNeverResolvesPlacement() {
        var foreign = new AcademicCatalog(UUID.randomUUID(), catalog.years(), catalog.grades(), catalog.sections());
        assertThat(AcademicPlacementPolicy.resolve(student, tenant,
                List.of(enrollment(tenant, 1, 3, true)), foreign, today).status()).isEqualTo("UNAVAILABLE");
    }
}
