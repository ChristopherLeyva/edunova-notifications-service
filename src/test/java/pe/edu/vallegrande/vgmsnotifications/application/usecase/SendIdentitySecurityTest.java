package pe.edu.vallegrande.vgmsnotifications.application.usecase;

import pe.edu.vallegrande.vgmsnotifications.application.usecase.delivery.NotificationDeliveryService;
import pe.edu.vallegrande.vgmsnotifications.application.usecase.delivery.NotificationConversationDelivery;
import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.*;
import java.util.*;
import java.util.function.Consumer;
import java.util.stream.Stream;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.MethodSource;
import pe.edu.vallegrande.vgmsnotifications.domain.model.*;
import pe.edu.vallegrande.vgmsnotifications.domain.model.command.SendNotificationCommand;
import pe.edu.vallegrande.vgmsnotifications.domain.port.out.*;
import pe.edu.vallegrande.vgmsnotifications.domain.exception.*;
import pe.edu.vallegrande.vgmsnotifications.domain.vo.FailureReason;
import pe.edu.vallegrande.vgmsnotifications.domain.vo.UserProfile;
import reactor.core.publisher.Mono;
import reactor.test.StepVerifier;

class SendIdentitySecurityTest {
    final UUID actorId=UUID.randomUUID(), tenant=UUID.randomUUID(), recipient=UUID.randomUUID();
    final CallerClientPort caller=mock(CallerClientPort.class);
    final NotificationInboxRepositoryPort inbox=mock(NotificationInboxRepositoryPort.class);
    final NotificationHistoryRepositoryPort history=mock(NotificationHistoryRepositoryPort.class);
    final NotificationQueueRepositoryPort queue=mock(NotificationQueueRepositoryPort.class);
    final ConversationRepositoryPort conversations=mock(ConversationRepositoryPort.class);
    final ConversationMessageRepositoryPort messages=mock(ConversationMessageRepositoryPort.class);
    final UserClientPort users=mock(UserClientPort.class);
    NotificationService service() {
        when(caller.requireAuthenticated()).thenReturn(Mono.just(new CallerClientPort.Caller(actorId,"DIRECTOR",tenant.toString())));
        return new NotificationService(new NotificationDeliveryService(inbox, history, queue, users, mock(NotificationMetricsClientPort.class), new BusinessErrors(), new NotificationConversationDelivery(conversations, messages, users)), history, new BusinessErrors(), ()->Mono.just(Optional.of(tenant)), caller);
    }
    SendNotificationCommand command() { return new SendNotificationCommand(recipient,null,"general","Notice","web","normal","Title",null,null); }
    @Test void anonymousCallerCannotPersistOrResolveRecipients() {
        var service=service();when(caller.requireAuthenticated()).thenReturn(Mono.error(new UnauthenticatedException("Denied")));
        StepVerifier.create(service.send(command())).expectError(UnauthenticatedException.class).verify();
        verifyNoInteractions(inbox,history,queue,conversations,messages,users);
    }
    @Test void suppliedForeignSenderIsRejectedBeforePersistence() {
        var request=command();request.setSenderUserId(UUID.randomUUID());
        StepVerifier.create(service().send(request)).expectErrorMatches(error->error instanceof BusinessException b&&b.reason()==FailureReason.ACCESS_DENIED).verify();
        verifyNoInteractions(inbox,history,queue,conversations,messages,users);
    }
    @Test void omittedSenderIsDerivedWithoutMutatingTheInput() {
        var service=service();var request=command();
        when(conversations.findDirectBetween(tenant,actorId,recipient)).thenReturn(Mono.empty());
        when(conversations.save(any())).thenAnswer(inv->{Conversation c=inv.getArgument(0);c.setId(UUID.randomUUID());return Mono.just(c);});
        when(inbox.save(any())).thenAnswer(inv->{NotificationInbox n=inv.getArgument(0);n.setId(UUID.randomUUID());return Mono.just(n);});
        when(history.save(any())).thenAnswer(inv->Mono.just(inv.getArgument(0)));
        when(users.getUser(actorId)).thenReturn(Mono.empty());
        when(users.getUserForAuthorization(recipient))
                .thenReturn(Mono.just(new UserProfile(recipient, "Padre", "Test", tenant.toString(), true)));
        when(conversations.findByIdForUpdate(any())).thenReturn(Mono.empty());
        StepVerifier.create(service.send(request)).assertNext(result->assertThat(result.getNotificationId()).isNotNull()).verifyComplete();
        verify(inbox).save(argThat(n->actorId.equals(n.getSenderUserId())));
        verify(history).save(argThat(n->actorId.equals(n.getSenderUserId())));
        assertThat(request.getSenderUserId()).isNull();
    }
    @ParameterizedTest @MethodSource("invalidCommands")
    void domainRejectsInvalidCommandsWithoutWrites(Consumer<SendNotificationCommand> change) {
        var request=command();change.accept(request);
        StepVerifier.create(service().send(request)).expectError(InvalidNotificationException.class).verify();
        verifyNoInteractions(inbox,history,queue,conversations,messages,users);
    }
    static Stream<Consumer<SendNotificationCommand>> invalidCommands() {
        return Stream.of(c->c.setMessage("x".repeat(5001)),c->c.setNotificationType("x".repeat(51)),
                c->c.setRecipientId(new UUID(0,0)),c->c.setTitle("x".repeat(101)),c->c.setChannel("unknown"),
                c->c.setPriority("unknown"),c->c.setIdempotencyKey(" "));
    }
}
