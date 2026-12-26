package pe.edu.vallegrande.vgmsnotifications.infrastructure.security;

import pe.edu.vallegrande.vgmsnotifications.domain.vo.FailureReason;
import pe.edu.vallegrande.vgmsnotifications.domain.exception.BusinessException;
import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import java.util.UUID;
import org.junit.jupiter.api.Test;
import pe.edu.vallegrande.vgmsnotifications.domain.port.out.CallerClientPort;
import reactor.core.publisher.Mono;
import reactor.test.StepVerifier;

class NotificationsAccessPolicyTest {
    private final CallerClientPort caller = mock(CallerClientPort.class);
    private final NotificationsAccessPolicy policy = new NotificationsAccessPolicy(caller);

    @Test
    void adminMayReadGlobalManagementDataWithoutTenant() {
        var admin = new CallerClientPort.Caller(UUID.randomUUID(), "ADMIN", null);
        when(caller.resolveWithTenant()).thenReturn(Mono.just(admin));

        StepVerifier.create(policy.requireManager())
                .expectNext(admin)
                .verifyComplete();
    }

    @Test
    void managerMayReadOnlyWhenTenantIsResolved() {
        var director = new CallerClientPort.Caller(UUID.randomUUID(), "DIRECTOR", UUID.randomUUID().toString());
        when(caller.resolveWithTenant()).thenReturn(Mono.just(director));

        StepVerifier.create(policy.requireManager())
                .expectNext(director)
                .verifyComplete();
    }

    @Test
    void nonManagerCannotReadManagementData() {
        when(caller.resolveWithTenant()).thenReturn(Mono.just(
                new CallerClientPort.Caller(UUID.randomUUID(), "PARENT", UUID.randomUUID().toString())));

        StepVerifier.create(policy.requireManager())
                .expectErrorMatches(error -> error instanceof BusinessException business
                        && business.reason() == FailureReason.ACCESS_DENIED)
                .verify();
    }

    @Test
    void managerWithoutTenantCannotFallBackToGlobalData() {
        when(caller.resolveWithTenant()).thenReturn(Mono.just(
                new CallerClientPort.Caller(UUID.randomUUID(), "DIRECTOR", null)));

        StepVerifier.create(policy.requireManager())
                .expectErrorSatisfies(error -> {
                    assertThat(error).isInstanceOfSatisfying(BusinessException.class, business ->
                        org.assertj.core.api.Assertions.assertThat(business.reason()).isEqualTo(FailureReason.ACCESS_DENIED));
                    assertThat(error).hasMessageContaining("sede");
                })
                .verify();
    }

    @Test
    void adminApprovesMobileAccessWithGlobalScope() {
        when(caller.resolveWithTenant()).thenReturn(Mono.just(
                new CallerClientPort.Caller(UUID.randomUUID(), "ADMIN", null)));

        StepVerifier.create(policy.requireAccessApprover())
                .expectNext(java.util.Optional.empty())
                .verifyComplete();
    }

    @Test
    void adminWorkingInsideAnInstitutionIsScopedToIt() {
        UUID school = UUID.randomUUID();
        when(caller.resolveWithTenant()).thenReturn(Mono.just(
                new CallerClientPort.Caller(UUID.randomUUID(), "ADMIN", school.toString())));

        StepVerifier.create(policy.requireAccessApprover())
                .expectNext(java.util.Optional.of(school))
                .verifyComplete();
    }

    @Test
    void directorApprovesMobileAccessOnlyForOwnInstitution() {
        UUID school = UUID.randomUUID();
        when(caller.resolveWithTenant()).thenReturn(Mono.just(
                new CallerClientPort.Caller(UUID.randomUUID(), "DIRECTOR", school.toString())));

        StepVerifier.create(policy.requireAccessApprover())
                .expectNext(java.util.Optional.of(school))
                .verifyComplete();
    }

    @org.junit.jupiter.params.ParameterizedTest
    @org.junit.jupiter.params.provider.ValueSource(strings = {"TEACHER", "STUDENT", "PARENT", "SECRETARY"})
    void otherRolesCannotApproveMobileAccess(String role) {
        when(caller.resolveWithTenant()).thenReturn(Mono.just(
                new CallerClientPort.Caller(UUID.randomUUID(), role, UUID.randomUUID().toString())));

        StepVerifier.create(policy.requireAccessApprover())
                .expectErrorMatches(error -> error instanceof BusinessException business
                        && business.reason() == FailureReason.ACCESS_DENIED)
                .verify();
    }

    @Test
    void directorWithoutInstitutionCannotApproveMobileAccess() {
        when(caller.resolveWithTenant()).thenReturn(Mono.just(
                new CallerClientPort.Caller(UUID.randomUUID(), "DIRECTOR", null)));

        StepVerifier.create(policy.requireAccessApprover())
                .expectErrorMatches(error -> error instanceof BusinessException business
                        && business.reason() == FailureReason.ACCESS_DENIED)
                .verify();
    }
    @org.junit.jupiter.params.ParameterizedTest
    @org.junit.jupiter.params.provider.ValueSource(strings = {
            "ADMIN", "DIRECTOR", "COORDINATOR", "COORDINADOR", "SECRETARY", "SECRETARIA", "DEVELOPER"
    })
    void existingStaffRolesMayManageJustifications(String role) {
        UUID userId = UUID.randomUUID();
        var authentication = new org.springframework.security.authentication.UsernamePasswordAuthenticationToken(
                userId.toString(), "", org.springframework.security.core.authority.AuthorityUtils
                        .createAuthorityList("ROLE_" + role));
        StepVerifier.create(policy.requireJustificationStaff().contextWrite(
                        org.springframework.security.core.context.ReactiveSecurityContextHolder
                                .withAuthentication(authentication)))
                .expectNext(userId).verifyComplete();
    }

    @Test
    void guardianCannotManageStaffJustifications() {
        var authentication = new org.springframework.security.authentication.UsernamePasswordAuthenticationToken(
                UUID.randomUUID().toString(), "", org.springframework.security.core.authority.AuthorityUtils
                        .createAuthorityList("ROLE_PARENT"));
        StepVerifier.create(policy.requireJustificationStaff().contextWrite(
                        org.springframework.security.core.context.ReactiveSecurityContextHolder
                                .withAuthentication(authentication)))
                .expectErrorMatches(error -> error instanceof BusinessException business
                        && business.reason() == FailureReason.ACCESS_DENIED).verify();
    }
    @Test
    void teacherMaySendWithinTenantWithoutManagementPrivileges() {
        var teacher = new CallerClientPort.Caller(UUID.randomUUID(), "TEACHER", UUID.randomUUID().toString());
        when(caller.resolveWithTenant()).thenReturn(Mono.just(teacher));
        StepVerifier.create(policy.requireSender()).expectNext(teacher).verifyComplete();
        StepVerifier.create(policy.requireManager()).expectError(BusinessException.class).verify();
    }

    @Test
    void teacherWithoutTenantCannotSend() {
        when(caller.resolveWithTenant()).thenReturn(Mono.just(
                new CallerClientPort.Caller(UUID.randomUUID(), "TEACHER", null)));
        StepVerifier.create(policy.requireSender()).expectError(BusinessException.class).verify();
    }

    @org.junit.jupiter.params.ParameterizedTest
    @org.junit.jupiter.params.provider.ValueSource(strings = {"STUDENT", "PARENT"})
    void recipientsCannotSendAsStaff(String role) {
        when(caller.resolveWithTenant()).thenReturn(Mono.just(
                new CallerClientPort.Caller(UUID.randomUUID(), role, UUID.randomUUID().toString())));
        StepVerifier.create(policy.requireSender()).expectError(BusinessException.class).verify();
    }
    @org.junit.jupiter.params.ParameterizedTest
    @org.junit.jupiter.params.provider.ValueSource(strings = {
            "ADMIN", "DIRECTOR", "COORDINATOR", "SECRETARY", "DEVELOPER"
    })
    void recipientReadersRequireTheirOwnReadPermission(String role) {
        var actor = new CallerClientPort.Caller(UUID.randomUUID(), role, UUID.randomUUID().toString());
        when(caller.resolveWithTenant()).thenReturn(Mono.just(actor));
        StepVerifier.create(policy.requireRecipientReader()).expectNext(actor).verifyComplete();
    }

    @org.junit.jupiter.params.ParameterizedTest
    @org.junit.jupiter.params.provider.ValueSource(strings = {"TEACHER", "PARENT", "STUDENT", "AUXILIARY", "GATEWAY"})
    void sendingOrSelfServiceDoesNotGrantRecipientReadAccess(String role) {
        when(caller.resolveWithTenant()).thenReturn(Mono.just(
                new CallerClientPort.Caller(UUID.randomUUID(), role, UUID.randomUUID().toString())));
        StepVerifier.create(policy.requireRecipientReader())
                .expectErrorMatches(error -> error instanceof BusinessException business
                        && business.reason() == FailureReason.ACCESS_DENIED).verify();
    }

    @Test
    void recipientReaderWithoutTenantCannotReadGlobalRecipients() {
        when(caller.resolveWithTenant()).thenReturn(Mono.just(
                new CallerClientPort.Caller(UUID.randomUUID(), "DIRECTOR", null)));
        StepVerifier.create(policy.requireRecipientReader()).expectError(BusinessException.class).verify();
    }

    @Test
    void administratorMayReadRecipientsWithoutTenant() {
        var admin = new CallerClientPort.Caller(UUID.randomUUID(), "ADMIN", null);
        when(caller.resolveWithTenant()).thenReturn(Mono.just(admin));
        StepVerifier.create(policy.requireRecipientReader()).expectNext(admin).verifyComplete();
    }

}
