package pe.edu.vallegrande.vgmsnotifications.application.usecase.audit;

import java.time.Instant;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicReference;
import java.util.function.Supplier;
import org.slf4j.Logger;
import pe.edu.vallegrande.vgmsnotifications.domain.port.out.TenantScopeClientPort;
import pe.edu.vallegrande.vgmsnotifications.domain.vo.AuditOutcome;
import reactor.core.publisher.Mono;

/**
 * Evidencia de auditoría por suscripción para mutaciones sensibles: acción, actor,
 * sede, recurso y resultado (SUCCESS, FAILED:&lt;tipo&gt; o CANCELLED), también cuando la
 * operación falla o se cancela. Nunca registra cuerpos, credenciales ni datos personales.
 * El evento se escribe con el logger del servicio auditado para conservar su origen.
 */
public final class MutationAudit {

    private static final String NO_TENANT = "none";

    private MutationAudit() {
    }

    /** Audita con la sede del contexto reactivo de la petición. */
    public static <T> Mono<T> audited(Logger log, String scope, String action, UUID actor, UUID resource,
            Supplier<Mono<T>> operation) {
        return Mono.deferContextual(context -> run(log, scope, action, actor,
                context.getOrDefault(TenantScopeClientPort.CONTEXT_KEY, (Object) NO_TENANT), resource, operation));
    }

    /** Audita con una sede explícita (por ejemplo, el ámbito de quien aprueba). */
    public static <T> Mono<T> audited(Logger log, String scope, String action, UUID actor, Object tenant, UUID resource,
            Supplier<Mono<T>> operation) {
        return Mono.defer(() -> run(log, scope, action, actor, tenant == null ? NO_TENANT : tenant, resource, operation));
    }

    private static <T> Mono<T> run(Logger log, String scope, String action, UUID actor, Object tenant, UUID resource,
            Supplier<Mono<T>> operation) {
        var outcome = new AtomicReference<>(AuditOutcome.CANCELLED.name());
        return Mono.defer(operation)
                .doOnSuccess(ignored -> outcome.set(AuditOutcome.SUCCESS.name()))
                .doOnError(error -> outcome.set(AuditOutcome.FAILED.name() + ":" + error.getClass().getSimpleName()))
                .doFinally(signal -> log.info(
                        "Mutation audit scope={} at={} action={} actor={} tenant={} resource={} outcome={}",
                        scope, Instant.now(), action, actor, tenant, resource, outcome.get()));
    }
}
