package pe.edu.vallegrande.vgmsnotifications.application.usecase.support;

import org.junit.jupiter.api.Test;
import pe.edu.vallegrande.vgmsnotifications.domain.exception.DependencyFailureException;
import pe.edu.vallegrande.vgmsnotifications.domain.exception.DependencyUnavailableException;
import reactor.core.publisher.Mono;
import reactor.test.StepVerifier;

import static org.assertj.core.api.Assertions.assertThat;

class FailureChainTest {

    @Test
    void compensationFailureTravelsWithTheOriginalError() {
        IllegalStateException original = new IllegalStateException("delivery failed");
        IllegalArgumentException compensation = new IllegalArgumentException("status not saved");

        Mono<String> flow = Mono.<String>error(original)
                .onErrorResume(error -> Mono.error(compensation)
                        .onErrorMap(secondary -> FailureChain.withSecondary(error, secondary))
                        .then(Mono.error(error)));

        StepVerifier.create(flow)
                .expectErrorSatisfies(error -> {
                    assertThat(error).isSameAs(original);
                    assertThat(error.getSuppressed()).containsExactly(compensation);
                })
                .verify();
    }

    @Test
    void successfulCompensationKeepsTheOriginalErrorAlone() {
        IllegalStateException original = new IllegalStateException("delivery failed");

        Mono<String> flow = Mono.<String>error(original)
                .onErrorResume(error -> Mono.empty()
                        .onErrorMap(secondary -> FailureChain.withSecondary(error, secondary))
                        .then(Mono.error(error)));

        StepVerifier.create(flow)
                .expectErrorSatisfies(error -> {
                    assertThat(error).isSameAs(original);
                    assertThat(error.getSuppressed()).isEmpty();
                })
                .verify();
    }

    @Test
    void anErrorIsNeverSuppressedIntoItself() {
        IllegalStateException original = new IllegalStateException("same");
        assertThat(FailureChain.withSecondary(original, original).getSuppressed()).isEmpty();
    }

    @Test
    void onlyDependencyFailuresAllowAGenericDisplayName() {
        assertThat(NotificationConversationNames.isDependencyFailure(new DependencyFailureException("x"))).isTrue();
        assertThat(NotificationConversationNames.isDependencyFailure(new DependencyUnavailableException("x"))).isTrue();
        assertThat(NotificationConversationNames.isDependencyFailure(new IllegalStateException("bug"))).isFalse();
    }
}
