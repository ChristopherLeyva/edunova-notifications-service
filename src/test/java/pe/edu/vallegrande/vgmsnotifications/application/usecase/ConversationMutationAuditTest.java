package pe.edu.vallegrande.vgmsnotifications.application.usecase;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.*;
import static org.mockito.ArgumentMatchers.*;
import java.time.Instant;
import java.util.UUID;
import java.util.List;
import java.util.stream.Stream;
import ch.qos.logback.classic.Logger;
import ch.qos.logback.core.read.ListAppender;
import org.slf4j.LoggerFactory;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.MethodSource;
import org.junit.jupiter.params.provider.Arguments;
import pe.edu.vallegrande.vgmsnotifications.domain.model.*;
import pe.edu.vallegrande.vgmsnotifications.domain.port.out.*;
import reactor.core.publisher.Mono;
import reactor.test.StepVerifier;

class ConversationMutationAuditTest {
    static Stream<Arguments> mutations() {
        return Stream.of("DELETE", "RESTORE", "PIN", "UPDATE").flatMap(action ->
                Stream.of("SUCCESS", "FAILED", "CANCELLED").map(outcome -> Arguments.of(action, outcome)));
    }
    @ParameterizedTest @MethodSource("mutations")
    void everyMutationOutcomeKeepsVerifiedIdentityAndDoesNotLogContent(String action, String outcome) {
        UUID tenant = UUID.randomUUID(), actor = UUID.randomUUID(), resource = UUID.randomUUID();
        var conversations = mock(ConversationRepositoryPort.class);
        var identity = mock(CallerClientPort.class);
        when(identity.requireAuthenticated()).thenReturn(Mono.just(new CallerClientPort.Caller(actor, "DIRECTOR", tenant.toString())));
        var conversation = pe.edu.vallegrande.vgmsnotifications.support.DomainFixtures.conversation();
        conversation.setId(resource);conversation.setTenantId(tenant);conversation.setCreatedBy(actor);
        conversation.setParticipants(List.of(actor));conversation.setIsActive(true);conversation.setTitle("Private title");
        if (action.equals("RESTORE")) conversation.setDeletedAt(java.time.LocalDateTime.now());
        when(conversations.findByIdForUpdate(resource)).thenReturn(outcome.equals("FAILED")
                ? Mono.error(new IllegalStateException("PRIVATE_FAILURE")) : outcome.equals("CANCELLED") ? Mono.never() : Mono.just(conversation));
        when(conversations.save(any())).thenReturn(Mono.just(conversation));
        when(conversations.setDeleted(eq(resource), eq(actor), anyBoolean())).thenReturn(Mono.just(conversation));
        var service = new ConversationService(conversations, mock(ConversationMessageRepositoryPort.class),
                mock(UserClientPort.class), identity, new BusinessErrors(), mock(TenantScopeClientPort.class), mock(InstitutionClientPort.class));
        var logger = (Logger) LoggerFactory.getLogger(ConversationService.class);
        var appender = new ListAppender<ch.qos.logback.classic.spi.ILoggingEvent>();
        appender.start();logger.addAppender(appender);
        try {
            Mono<?> operation = switch (action) {
                case "DELETE" -> service.deleteConversation(resource, actor);
                case "RESTORE" -> service.restoreConversation(resource, actor);
                case "PIN" -> service.pinConversation(resource, true, actor);
                default -> service.updateConversation(resource, "Private replacement", actor);
            };
            operation = operation.contextWrite(context -> context.put("correlationId", "audit-test-reference"));
            if (outcome.equals("CANCELLED")) StepVerifier.create(operation).thenAwait(java.time.Duration.ofMillis(1)).thenCancel().verify();
            else if (outcome.equals("FAILED")) StepVerifier.create(operation).expectError(IllegalStateException.class).verify();
            else StepVerifier.create(operation.then()).verifyComplete();
            var entries = appender.list.stream().map(event -> event.getFormattedMessage())
                    .filter(message -> message.startsWith("Conversation mutation ")).toList();
            assertThat(entries).hasSize(1);
            String entry = entries.getFirst();
            assertThat(entry).contains("action=" + action + "_CONVERSATION", "actor=" + actor,
                    "tenant=" + tenant, "resource=" + resource, "outcome=" + outcome, "correlationId=audit-test-reference")
                    .doesNotContain("Private title", "Private replacement", "PRIVATE_FAILURE");
            Instant.parse(entry.substring(entry.indexOf("timestamp=") + 10, entry.indexOf(" correlationId=")));
        } finally { logger.detachAppender(appender);appender.stop(); }
    }
}
