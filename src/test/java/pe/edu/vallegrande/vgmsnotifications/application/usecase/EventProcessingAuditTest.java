package pe.edu.vallegrande.vgmsnotifications.application.usecase;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.*;
import java.util.UUID;
import ch.qos.logback.classic.Logger;
import ch.qos.logback.classic.spi.ILoggingEvent;
import ch.qos.logback.core.read.ListAppender;
import org.slf4j.LoggerFactory;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import pe.edu.vallegrande.vgmsnotifications.domain.model.NotificationEvent;
import pe.edu.vallegrande.vgmsnotifications.domain.port.out.*;
import reactor.core.publisher.Mono;
import reactor.test.StepVerifier;

class EventProcessingAuditTest {
    @ParameterizedTest @ValueSource(strings={"SUCCESS","FAILED","CANCELLED"})
    void auditsEffectiveOutcomeWithoutPayloadOrExceptionText(String outcome) {
        var repository=mock(NotificationEventRepositoryPort.class);
        var event=new NotificationEvent();event.setId(UUID.randomUUID());event.setTenantId(UUID.randomUUID());
        event.setPayload("private-payload");
        when(repository.save(event)).thenReturn(switch(outcome){
            case "FAILED"->Mono.error(new IllegalStateException("private-error"));
            case "CANCELLED"->Mono.never();
            default->Mono.just(event);
        });
        var service=new NotificationEventService(repository,mock(EventPayloadClientPort.class),mock(TenantScopeClientPort.class),
                mock(CallerClientPort.class),mock(EventPublisherClientPort.class));
        var logger=(Logger)LoggerFactory.getLogger(NotificationEventService.class);
        var appender=new ListAppender<ILoggingEvent>();appender.start();logger.addAppender(appender);
        try {
            var verifier=StepVerifier.create(service.processEvent(event));
            switch(outcome){
                case "FAILED"->verifier.expectError(IllegalStateException.class).verify();
                case "CANCELLED"->verifier.thenCancel().verify();
                default->verifier.verifyComplete();
            }
            assertThat(appender.list).singleElement().satisfies(entry->assertThat(entry.getFormattedMessage())
                    .contains("outcome="+outcome,"tenant="+event.getTenantId(),"event="+event.getId())
                    .doesNotContain("private-error","private-payload","ON_ERROR"));
        } finally {logger.detachAppender(appender);appender.stop();}
    }
}
