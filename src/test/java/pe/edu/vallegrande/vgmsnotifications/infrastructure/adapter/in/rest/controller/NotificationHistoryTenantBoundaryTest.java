package pe.edu.vallegrande.vgmsnotifications.infrastructure.adapter.in.rest.controller;

import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.context.ReactiveSecurityContextHolder;
import pe.edu.vallegrande.vgmsnotifications.domain.model.result.PageResult;
import pe.edu.vallegrande.vgmsnotifications.domain.port.in.SendNotificationUseCase;
import pe.edu.vallegrande.vgmsnotifications.infrastructure.security.RequestTenant;
import reactor.core.publisher.Mono;
import reactor.test.StepVerifier;
import reactor.util.context.Context;
import static org.mockito.Mockito.*;

class NotificationHistoryTenantBoundaryTest {
    @Test
    void historyPassesOnlyTheVerifiedRequestTenantToTheUseCase() {
        var useCase = mock(SendNotificationUseCase.class);
        var controller = new NotificationRest(useCase);
        UUID tenant = UUID.randomUUID();
        when(useCase.getAllHistory(0, 20, tenant, "DIRECTOR"))
                .thenReturn(Mono.just(new PageResult<>(List.of(), 0, 20, 0)));
        var actor = new UsernamePasswordAuthenticationToken(UUID.randomUUID().toString(), null,
                List.of(new SimpleGrantedAuthority("ROLE_DIRECTOR")));
        StepVerifier.create(controller.getAllHistory(0, 20)
                        .contextWrite(ReactiveSecurityContextHolder.withAuthentication(actor))
                        .contextWrite(Context.of(RequestTenant.KEY, tenant)))
                .expectNextCount(1).verifyComplete();
        verify(useCase).getAllHistory(0, 20, tenant, "DIRECTOR");
        verifyNoMoreInteractions(useCase);
    }

    @Test
    void anonymousHistoryNeverReachesTheUseCase() {
        var useCase = mock(SendNotificationUseCase.class);
        StepVerifier.create(new NotificationRest(useCase).getAllHistory(0, 20))
                .expectError(pe.edu.vallegrande.vgmsnotifications.domain.exception.UnauthenticatedException.class).verify();
        verifyNoInteractions(useCase);
    }
}
