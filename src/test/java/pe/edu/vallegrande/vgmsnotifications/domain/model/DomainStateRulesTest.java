package pe.edu.vallegrande.vgmsnotifications.domain.model;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.time.LocalDateTime;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import pe.edu.vallegrande.vgmsnotifications.domain.exception.InvalidNotificationException;
import pe.edu.vallegrande.vgmsnotifications.domain.vo.AttendanceStatus;
import pe.edu.vallegrande.vgmsnotifications.domain.vo.ListWindow;
import reactor.core.publisher.Flux;
import reactor.test.StepVerifier;

class DomainStateRulesTest {

    private static final LocalDateTime NOW = LocalDateTime.of(2026, 12, 1, 10, 0);

    @Test
    void inboxRequiresRecipientAndStartsUnreadAndUnacknowledged() {
        assertThatThrownBy(() -> NotificationInbox.create(null, UUID.randomUUID(), NOW))
                .isInstanceOf(InvalidNotificationException.class);

        UUID recipient = UUID.randomUUID();
        NotificationInbox inbox = NotificationInbox.create(recipient, null, NOW);
        assertThat(inbox.getRecipientUserId()).isEqualTo(recipient);
        assertThat(inbox.getIsRead()).isFalse();
        assertThat(inbox.getIsAcknowledged()).isFalse();
        assertThat(inbox.getCreatedAt()).isEqualTo(NOW);
    }

    @Test
    void inboxReadingKeepsTheFirstReadMomentAndAcknowledgementIsExplicit() {
        NotificationInbox inbox = NotificationInbox.create(UUID.randomUUID(), null, NOW);
        inbox.markRead();
        LocalDateTime firstRead = inbox.getReadAt();
        inbox.markRead();
        assertThat(inbox.getIsRead()).isTrue();
        assertThat(inbox.getReadAt()).isEqualTo(firstRead);

        inbox.acknowledge(NOW);
        assertThat(inbox.getIsAcknowledged()).isTrue();
        assertThat(inbox.getAcknowledgedAt()).isEqualTo(NOW);
    }

    @Test
    void persistedInboxRequiresIdentityAndKeepsItsState() {
        assertThatThrownBy(() -> NotificationInbox.restore(null, UUID.randomUUID(), true, NOW, false, null))
                .isInstanceOf(InvalidNotificationException.class);
        NotificationInbox inbox = NotificationInbox.restore(UUID.randomUUID(), UUID.randomUUID(), true, NOW, null, null);
        assertThat(inbox.getIsRead()).isTrue();
        assertThat(inbox.getReadAt()).isEqualTo(NOW);
        assertThat(inbox.getIsAcknowledged()).isFalse();
    }

    @Test
    void messageRequiresConversationSenderAndBodyAndEditsThroughTheModel() {
        UUID conversation = UUID.randomUUID();
        UUID sender = UUID.randomUUID();
        assertThatThrownBy(() -> ConversationMessage.create(null, sender, "A", "hola", null, null, NOW))
                .isInstanceOf(InvalidNotificationException.class);
        assertThatThrownBy(() -> ConversationMessage.create(conversation, sender, "A", "  ", null, null, NOW))
                .isInstanceOf(InvalidNotificationException.class);

        ConversationMessage message = ConversationMessage.create(conversation, sender, "A", "hola", null, "web", NOW);
        assertThat(message.getIsRead()).isFalse();
        message.edit("  editado  ", sender, NOW);
        assertThat(message.getBody()).isEqualTo("editado");
        assertThat(message.getEditedAt()).isEqualTo(NOW);
        assertThat(message.getUpdatedBy()).isEqualTo(sender.toString());
        assertThatThrownBy(() -> message.edit("", sender, NOW)).isInstanceOf(InvalidNotificationException.class);
    }

    @Test
    void queueRequiresRecipientChannelTypeAndBody() {
        UUID recipient = UUID.randomUUID();
        assertThatThrownBy(() -> new NotificationQueue(null, "web", "general", "normal", "t", "b"))
                .isInstanceOf(InvalidNotificationException.class);
        assertThatThrownBy(() -> new NotificationQueue(recipient, " ", "general", "normal", "t", "b"))
                .isInstanceOf(InvalidNotificationException.class);
        assertThatThrownBy(() -> new NotificationQueue(recipient, "web", null, "normal", "t", "b"))
                .isInstanceOf(InvalidNotificationException.class);
        assertThatThrownBy(() -> new NotificationQueue(recipient, "web", "general", "normal", "t", ""))
                .isInstanceOf(InvalidNotificationException.class);
        NotificationQueue queue = new NotificationQueue(recipient, "web", "general", "normal", "t", "b");
        assertThat(queue.getStatus()).isEqualTo("PENDING");
        assertThat(queue.getRetryCount()).isZero();
    }

    @Test
    void attendanceCodesAreTyped() {
        assertThat(AttendanceStatus.fromCode("F")).contains(AttendanceStatus.ABSENT);
        assertThat(AttendanceStatus.fromCode("J")).contains(AttendanceStatus.EXCUSED);
        assertThat(AttendanceStatus.fromCode("X")).isEmpty();
        assertThat(AttendanceStatus.fromCode(null)).isEmpty();
        assertThat(new AttendanceRecord(1L, "s", "n", "F", null, null, null).isAbsence()).isTrue();
        assertThat(new AttendanceRecord(1L, "s", "n", "T", null, null, null).isAbsence()).isFalse();
    }

    @Test
    void listWindowIsBoundedAndSkipsTheRequestedOffset() {
        assertThatThrownBy(() -> new ListWindow(0, 0)).isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> new ListWindow(101, 0)).isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> new ListWindow(10, -1)).isInstanceOf(IllegalArgumentException.class);
        assertThat(ListWindow.of(null, null, ListWindow.DEFAULT_LIMIT)).isEqualTo(new ListWindow(50, 0));
        StepVerifier.create(new ListWindow(2, 1).apply(Flux.range(1, 10))).expectNext(2, 3).verifyComplete();
    }
}
