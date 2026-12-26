package pe.edu.vallegrande.vgmsnotifications.domain.model;

import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import java.math.BigDecimal;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import pe.edu.vallegrande.vgmsnotifications.domain.exception.BusinessException;
import pe.edu.vallegrande.vgmsnotifications.domain.model.command.EventPayload;

class NotificationEventPayloadTest {
    private static final UUID STUDENT = UUID.randomUUID();

    private static EventPayload with(Long attendanceId, String status, BigDecimal grade, UUID eventId) {
        return new EventPayload(STUDENT, attendanceId, null, status, grade, null, null, null, eventId, null, null, null);
    }

    @Test
    void supportedEventsRequireANonzeroStudentIdentity() {
        for (String type : java.util.List.of("ABSENCE", "TARDINESS", "ATTENDANCE_RECORDED")) {
            assertThatCode(() -> NotificationEventPayload.validate(type, "attendance", EventPayload.forStudent(STUDENT)))
                    .doesNotThrowAnyException();
        }
        assertThatThrownBy(() -> NotificationEventPayload.validate("ABSENCE", "attendance", EventPayload.forStudent(new UUID(0, 0))))
                .isInstanceOf(BusinessException.class);
        assertThatThrownBy(() -> NotificationEventPayload.validate("ABSENCE", "attendance", EventPayload.forStudent(null)))
                .isInstanceOf(BusinessException.class);
        assertThatThrownBy(() -> NotificationEventPayload.validate("ABSENCE", "attendance", null)).isInstanceOf(BusinessException.class);
    }

    @Test
    void rejectsUnknownEventsSourcesAndContentThatDoesNotFitTheSource() {
        for (EventPayload invalid : java.util.List.of(with(-1L, null, null, null), with(0L, null, null, null),
                with(null, "UNKNOWN", null, null), with(null, null, new BigDecimal("18"), null),
                with(null, null, null, new UUID(0, 0)))) {
            assertThatThrownBy(() -> NotificationEventPayload.validate("ATTENDANCE_RECORDED", "attendance", invalid))
                    .isInstanceOf(BusinessException.class);
        }
        assertThatThrownBy(() -> NotificationEventPayload.validate("GRADE_PUBLISHED", "grading", with(null, null, new BigDecimal("21"), null)))
                .isInstanceOf(BusinessException.class);
        assertThatThrownBy(() -> NotificationEventPayload.validate("ABSENCE", "grading", EventPayload.forStudent(STUDENT))).isInstanceOf(BusinessException.class);
        assertThatThrownBy(() -> NotificationEventPayload.validate("UNKNOWN", "attendance", EventPayload.forStudent(STUDENT))).isInstanceOf(BusinessException.class);
        assertThatThrownBy(() -> NotificationEventPayload.validate("ABSENCE", "unknown", EventPayload.forStudent(STUDENT))).isInstanceOf(BusinessException.class);
        assertThatCode(() -> NotificationEventPayload.validate("GRADE_PUBLISHED", "grading", with(null, null, new BigDecimal("18.5"), null)))
                .doesNotThrowAnyException();
        assertThatCode(() -> NotificationEventPayload.validate("ATTENDANCE_RECORDED", "attendance", with(1L, "F", null, UUID.randomUUID())))
                .doesNotThrowAnyException();
    }
}
