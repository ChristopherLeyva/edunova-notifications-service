package pe.edu.vallegrande.vgmsnotifications.infrastructure.adapter.in.rest.controller;

import pe.edu.vallegrande.vgmsnotifications.infrastructure.adapter.in.rest.mapper.InboxRestMapper;
import pe.edu.vallegrande.vgmsnotifications.domain.port.in.GetInboxUseCase;
import pe.edu.vallegrande.vgmsnotifications.domain.model.NotificationInbox;
import pe.edu.vallegrande.vgmsnotifications.infrastructure.security.TestSecurityConfig;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.reactive.WebFluxTest;
import org.springframework.context.annotation.Import;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.reactive.server.WebTestClient;
import reactor.core.publisher.Flux;
import reactor.core.publisher.Mono;

import java.time.LocalDateTime;
import java.util.UUID;

import static org.mockito.Mockito.when;

@WebFluxTest(NotificationInboxRest.class)
@Import({TestSecurityConfig.class, InboxRestMapper.class})
class InboxRestTest {

    @Autowired
    private WebTestClient webTestClient;

    @MockitoBean
    private GetInboxUseCase inboxService;

    @Test
    void shouldListInboxEntries() {
        UUID userId = UUID.randomUUID();
        NotificationInbox n1 = createInbox(UUID.randomUUID(), userId);
        NotificationInbox n2 = createInbox(UUID.randomUUID(), userId);

        when(inboxService.getInbox(userId, 20, 0))
                .thenReturn(Flux.just(n1, n2));

        clientFor(userId).get().uri("/api/v1/notifications/inbox/users/{userId}", userId)
                .exchange()
                .expectStatus().isOk()
                .expectBody()
                .jsonPath("$[0].title").isEqualTo("Test Title")
                .jsonPath("$[1].title").isEqualTo("Test Title");
    }

    @Test
    void shouldReturnEmptyInbox() {
        UUID userId = UUID.randomUUID();

        when(inboxService.getInbox(userId, 20, 0))
                .thenReturn(Flux.empty());

        clientFor(userId).get().uri("/api/v1/notifications/inbox/users/{userId}", userId)
                .exchange()
                .expectStatus().isOk()
                .expectBody().json("[]");
    }

    @Test
    void shouldMarkAsRead() {
        UUID inboxId = UUID.randomUUID();
        UUID userId = UUID.randomUUID();
        NotificationInbox updated = createInbox(inboxId, userId);
        updated.markRead();

        when(inboxService.markRead(inboxId, userId)).thenReturn(Mono.just(updated));

        clientFor(userId).put().uri("/api/v1/notifications/inbox/{id}/read?userId={userId}", inboxId, userId)
                .exchange()
                .expectStatus().isOk()
                .expectBody()
                .jsonPath("$.id").isEqualTo(inboxId.toString())
                .jsonPath("$.isRead").isEqualTo(true);
    }

    @Test
    void shouldMarkAllAsRead() {
        UUID userId = UUID.randomUUID();

        when(inboxService.markAllRead(userId)).thenReturn(Mono.just(5));

        clientFor(userId).put().uri("/api/v1/notifications/inbox/read-all?userId={userId}", userId)
                .exchange()
                .expectStatus().isOk();
    }

    @Test
    void cannotReadAnotherUsersInboxByChangingPath() {
        clientFor(UUID.randomUUID()).get().uri("/api/v1/notifications/inbox/users/{userId}", UUID.randomUUID())
                .exchange().expectStatus().isForbidden();
        org.mockito.Mockito.verifyNoInteractions(inboxService);
    }

    @Test
    void cannotMarkAnotherUsersInboxByChangingParameter() {
        clientFor(UUID.randomUUID()).put().uri("/api/v1/notifications/inbox/{id}/read?userId={userId}",
                        UUID.randomUUID(), UUID.randomUUID()).exchange().expectStatus().isForbidden();
        org.mockito.Mockito.verifyNoInteractions(inboxService);
    }

    @Test
    void rejectsNilInboxIdentifiersBeforeCallingTheUseCase() {
        UUID actor = UUID.randomUUID();
        UUID nil = new UUID(0, 0);
        var client = clientFor(actor);
        client.get().uri("/api/v1/notifications/inbox/users/{userId}", nil)
                .exchange().expectStatus().isEqualTo(422);
        client.put().uri("/api/v1/notifications/inbox/{id}/read?userId={userId}", nil, actor)
                .exchange().expectStatus().isEqualTo(422);
        client.put().uri("/api/v1/notifications/inbox/read-all?userId={userId}", nil)
                .exchange().expectStatus().isEqualTo(422);
        org.mockito.Mockito.verifyNoInteractions(inboxService);
    }

    private WebTestClient clientFor(UUID userId) {
        var auth = new org.springframework.security.authentication.UsernamePasswordAuthenticationToken(
                userId.toString(), null, java.util.List.of(new org.springframework.security.core.authority.SimpleGrantedAuthority("ROLE_PARENT")));
        return webTestClient.mutateWith(org.springframework.security.test.web.reactive.server.SecurityMockServerConfigurers.mockAuthentication(auth));
    }

    @ParameterizedTest
    @ValueSource(strings = {"limit=0", "limit=-1", "limit=101", "offset=-1"})
    void invalidInboxPaginationIsRejectedByNativeWebFluxValidation(String query) {
        UUID userId = UUID.randomUUID();
        clientFor(userId).get().uri("/api/v1/notifications/inbox/users/" + userId + "?" + query)
                .exchange().expectStatus().isEqualTo(422).expectBody()
                .jsonPath("$.fieldErrors[0].field").isEqualTo(query.split("=")[0]);
        org.mockito.Mockito.verifyNoInteractions(inboxService);
    }

    @Test
    void maximumInboxPageSizeAndZeroOffsetAreAccepted() {
        UUID userId = UUID.randomUUID();
        when(inboxService.getInbox(userId, 100, 0)).thenReturn(Flux.empty());
        clientFor(userId).get().uri("/api/v1/notifications/inbox/users/" + userId + "?limit=100&offset=0")
                .exchange().expectStatus().isOk();
        org.mockito.Mockito.verify(inboxService).getInbox(userId, 100, 0);
    }

    private NotificationInbox createInbox(UUID id, UUID userId) {
        NotificationInbox n = NotificationInbox.create(userId, null, null);
        n.setId(id);
        n.setSenderUserId(userId);
        n.setNotificationType("falta");
        n.setTitle("Test Title");
        n.setBody("Test body");
        n.setChannel("web");
        n.setCategory("TEST");
        n.setCreatedAt(LocalDateTime.now(java.time.ZoneId.of("America/Lima")));
        return n;
    }
}
