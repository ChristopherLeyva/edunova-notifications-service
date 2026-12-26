package pe.edu.vallegrande.vgmsnotifications.application.usecase;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import pe.edu.vallegrande.vgmsnotifications.domain.model.Conversation;
import pe.edu.vallegrande.vgmsnotifications.domain.model.Justification;
import pe.edu.vallegrande.vgmsnotifications.domain.exception.BusinessException;
import static org.assertj.core.api.Assertions.*;

class AggregateLifecycleTest {
    @Test
    void reviewIsOneWayAndRejectRequiresReason() {
        var now = LocalDateTime.now();
        var request = Justification.request(UUID.randomUUID(), 7L, UUID.randomUUID(), "Student", UUID.randomUUID(),
                LocalDate.now(), "Reason", "https://example.test/evidence", UUID.randomUUID(), now);
        var reviewer = UUID.randomUUID();
        assertThatThrownBy(() -> request.review(Justification.STATUS_REJECTED, " ", reviewer, now)).isInstanceOf(BusinessException.class);
        request.review(Justification.STATUS_APPROVED, null, reviewer, now);
        assertThat(request.getApprovedBy()).isEqualTo(reviewer);
        assertThatThrownBy(() -> request.review(Justification.STATUS_REJECTED, "Reason", reviewer, now)).isInstanceOf(BusinessException.class);
    }
    @Test
    void conversationRequiresCreatorMembershipAndCannotPinDeletedContent() {
        var creator = UUID.randomUUID();
        assertThatThrownBy(() -> Conversation.create("Title", "direct", creator, List.of(UUID.randomUUID()), UUID.randomUUID(), LocalDateTime.now()))
                .isInstanceOf(BusinessException.class);
        var conversation = Conversation.create("Title", "direct", creator, List.of(creator), UUID.randomUUID(), LocalDateTime.now());
        conversation.setDeletedAt(LocalDateTime.now());
        assertThatThrownBy(() -> conversation.pin(true, LocalDateTime.now())).isInstanceOf(BusinessException.class);
    }
    @Test
    void aggregateConstructionAndRequiredMutationsRejectInvalidValues() {
        UUID creator = UUID.randomUUID();
        var now = LocalDateTime.now();
        assertThatThrownBy(() -> Conversation.create("Title", "direct", creator, List.of(creator), new UUID(0, 0), now))
                .isInstanceOf(BusinessException.class);
        var conversation = Conversation.create("Title", "direct", creator, List.of(creator), UUID.randomUUID(), now);
        assertThatThrownBy(() -> conversation.setTitle(" ")).isInstanceOf(BusinessException.class);
        assertThat(conversation.getTitle()).isEqualTo("Title");
        assertThatThrownBy(() -> conversation.setParticipants(java.util.Arrays.asList(creator, null))).isInstanceOf(BusinessException.class);
        assertThat(conversation.getParticipants()).containsExactly(creator);
        var request = Justification.request(UUID.randomUUID(), 7L, UUID.randomUUID(), "Student", UUID.randomUUID(),
                LocalDate.now(), "Reason", "https://example.test/evidence", UUID.randomUUID(), now);
        assertThatThrownBy(() -> request.setParentId(null)).isInstanceOf(BusinessException.class);
        assertThatThrownBy(() -> request.setAttendanceId(0L)).isInstanceOf(BusinessException.class);
        assertThatThrownBy(() -> request.setStatus("UNKNOWN")).isInstanceOf(BusinessException.class);
        assertThat(request.getStatus()).isEqualTo(Justification.STATUS_PENDING);
    }
}
