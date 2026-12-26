package pe.edu.vallegrande.vgmsnotifications.infrastructure;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.List;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicReference;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.context.ReactiveSecurityContextHolder;
import org.springframework.web.reactive.function.client.ClientRequest;
import org.springframework.web.reactive.function.client.ClientResponse;
import org.springframework.web.reactive.function.client.WebClient;
import pe.edu.vallegrande.vgmsnotifications.infrastructure.adapter.out.client.security.SecurityCallerClientAdapter;
import pe.edu.vallegrande.vgmsnotifications.infrastructure.security.RequestTenant;
import pe.edu.vallegrande.vgmsnotifications.infrastructure.adapter.out.client.user.UserClientAdapter;
import reactor.core.publisher.Mono;
import reactor.test.StepVerifier;

class UserChildrenClientTest {
    @Test
    void usesServiceIdentityAndReadsStudentIdInsteadOfRelationshipId() {
        UUID parent = UUID.randomUUID();
        UUID student = UUID.randomUUID();
        UUID tenant = UUID.randomUUID();
        AtomicReference<ClientRequest> captured = new AtomicReference<>();
        WebClient.Builder builder = WebClient.builder().exchangeFunction(request -> {
            captured.set(request);
            return Mono.just(ClientResponse.create(HttpStatus.OK).header("Content-Type", "application/json")
                    .body("{\"success\":true,\"data\":[{\"id\":17,\"parentId\":\"" + parent + "\",\"studentId\":\"" + student + "\"}]}").build());
        });
        var client = new UserClientAdapter(builder, "http://user.test", pe.edu.vallegrande.vgmsnotifications.infrastructure.adapter.out.client.ServiceIdentityFixture.configured());
        var auth = new UsernamePasswordAuthenticationToken(parent.toString(), null,
                List.of(new SimpleGrantedAuthority("ROLE_PARENT")));
        StepVerifier.create(client.getParentChildren(parent)
                        .contextWrite(ReactiveSecurityContextHolder.withAuthentication(auth))
                        .contextWrite(ctx -> ctx.put(RequestTenant.KEY, tenant)))
                .expectNext(List.of(student)).verifyComplete();
        assertThat(captured.get().headers()).doesNotContainKeys("X-User-Id", "X-User-Role", "X-Tenant-Id", "X-Internal-Secret");
        assertThat(captured.get().headers().getFirst("Authorization")).isEqualTo("Bearer test-service-token");
    }
}
