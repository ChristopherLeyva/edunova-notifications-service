package pe.edu.vallegrande.vgmsnotifications.infrastructure.adapter.out.client.enrollment;

import okhttp3.mockwebserver.MockResponse;
import okhttp3.mockwebserver.MockWebServer;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.web.reactive.function.client.WebClient;
import reactor.test.StepVerifier;
import reactor.core.publisher.Mono;
import pe.edu.vallegrande.vgmsnotifications.domain.port.out.CallerClientPort;

import java.io.IOException;
import java.util.UUID;

class EnrollmentClientTest {

    private MockWebServer server;
    private EnrollmentClientAdapter client;

    @BeforeEach
    void setUp() {
        server = new MockWebServer();
        client = new EnrollmentClientAdapter(WebClient.builder(), "http://localhost:" + server.getPort(), pe.edu.vallegrande.vgmsnotifications.infrastructure.adapter.out.client.ServiceIdentityFixture.configured());
    }

    @AfterEach
    void tearDown() throws IOException {
        server.shutdown();
    }

    @Test
    void shouldReturnStudentIdsByGrade() throws Exception {
        UUID id1 = UUID.randomUUID();
        UUID id2 = UUID.randomUUID();
        server.enqueue(new MockResponse()
                .setBody("[{\"studentId\": \"%s\", \"gradeId\": 1}, {\"studentId\": \"%s\", \"gradeId\": 1}]".formatted(id1, id2))
                .addHeader("Content-Type", "application/json"));

        StepVerifier.create(client.getStudentsByGrade(1, 2026))
                .expectNextMatches(list -> list.size() == 2 && list.contains(id1) && list.contains(id2))
                .verifyComplete();
        var request = server.takeRequest();
        org.assertj.core.api.Assertions.assertThat(request.getHeader("Authorization")).isEqualTo("Bearer test-service-token");
        org.assertj.core.api.Assertions.assertThat(request.getHeader("X-User-Role")).isNull();
        org.assertj.core.api.Assertions.assertThat(request.getHeader("X-Tenant-Id")).isNull();
        org.assertj.core.api.Assertions.assertThat(request.getHeader("X-Internal-Secret")).isNull();
    }

    @Test
    void shouldFilterByGradeId() {
        UUID id1 = UUID.randomUUID();
        server.enqueue(new MockResponse()
                .setBody("[{\"studentId\": \"%s\", \"gradeId\": 1}, {\"studentId\": \"%s\", \"gradeId\": 2}]".formatted(id1, UUID.randomUUID()))
                .addHeader("Content-Type", "application/json"));

        StepVerifier.create(client.getStudentsByGrade(1, 2026))
                .expectNextMatches(list -> list.size() == 1 && list.getFirst().equals(id1))
                .verifyComplete();
    }

    @Test
    void shouldReturnStudentIdsBySection() {
        UUID id = UUID.randomUUID();
        server.enqueue(new MockResponse()
                .setBody("[{\"studentId\": \"%s\"}]".formatted(id))
                .addHeader("Content-Type", "application/json"));

        StepVerifier.create(client.getStudentsBySection(1, 2, 2026))
                .expectNextMatches(list -> list.size() == 1 && list.getFirst().equals(id))
                .verifyComplete();
    }
    @Test
    void studentContextRequestUsesScopedBearerWithoutForwardedIdentity() throws Exception {
        server.enqueue(new MockResponse().setBody("[]").addHeader("Content-Type", "application/json"));
        StepVerifier.create(client.getStudentEnrollments(UUID.randomUUID(), UUID.randomUUID()))
                .expectNextMatches(items -> items.isEmpty()).verifyComplete();
        var request = server.takeRequest();
        org.assertj.core.api.Assertions.assertThat(request.getHeader("Authorization")).isEqualTo("Bearer test-service-token");
        org.assertj.core.api.Assertions.assertThat(request.getHeader("X-Internal-Secret")).isNull();
        org.assertj.core.api.Assertions.assertThat(request.getHeader("X-User-Id")).isNull();
        org.assertj.core.api.Assertions.assertThat(request.getHeader("X-Tenant-Id")).isNull();
    }
}
