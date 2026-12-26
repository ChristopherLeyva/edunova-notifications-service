package pe.edu.vallegrande.vgmsnotifications.infrastructure.security;

import static org.assertj.core.api.Assertions.assertThat;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;
import org.yaml.snakeyaml.Yaml;
import org.springframework.http.server.PathContainer;
import org.springframework.web.util.pattern.PathPatternParser;

/** Deployment and gateway contract; does not claim the deployment server has been reconfigured. */
class InternalEndpointIsolationContractTest {
    @org.junit.jupiter.params.ParameterizedTest
    @org.junit.jupiter.params.provider.ValueSource(strings = {"20261121", "20261126", "20261126-deployed", "20261129"})
    void recordedRuntimeHasNoPublicPortOrProxyAttachment(String observation) throws Exception {
        var evidence = new com.fasterxml.jackson.databind.ObjectMapper().readTree(
                Files.readString(Path.of("docs/security/evidence/runtime-isolation-" + observation + ".json")));
        assertThat(evidence.path("host_port_bindings").size()).isZero();
        assertThat(evidence.path("publish_all_ports").asBoolean()).isFalse();
        assertThat(evidence.path("host_network_mode").asText()).isNotEqualTo("host");
        assertThat(evidence.path("traefik_labels").size()).isZero();
        assertThat(evidence.path("networks").toString()).doesNotContain("paas-proxy-network");
        assertThat(evidence.path("network_ports").path("5088/tcp").isNull()).isTrue();
        assertThat(evidence.path("running").asBoolean()).isTrue();
        assertThat(evidence.path("networks").size()).isEqualTo(1);
        if (evidence.has("gateway")) {
            assertThat(evidence.path("gateway").path("running").asBoolean()).isTrue();
            assertThat(evidence.path("gateway").path("shares_backend_network").asBoolean()).isTrue();
            assertThat(evidence.path("gateway").path("networks").toString())
                    .contains(evidence.path("networks").get(0).asText());
        }
    }

    @Test
    void latestObservationIncludesTheActualBackendNetworkAndPublicRejections() throws Exception {
        var evidence = new com.fasterxml.jackson.databind.ObjectMapper().readTree(
                Files.readString(Path.of("docs/security/evidence/runtime-isolation-20261129.json")));
        var network = evidence.path("backend_network");
        assertThat(network.path("name").asText()).isEqualTo(evidence.path("networks").get(0).asText());
        assertThat(network.path("driver").asText()).isEqualTo("bridge");
        assertThat(network.path("scope").asText()).isEqualTo("local");
        assertThat(network.path("ingress").asBoolean()).isFalse();
        assertThat(network.path("attachable").asBoolean()).isFalse();
        assertThat(network.path("observed_members").path("vg-ms-notifications").asText())
                .isEqualTo(evidence.path("container_id").asText());
        assertThat(network.path("observed_members").path("vg-ms-gateway").asText())
                .isEqualTo(evidence.path("gateway").path("container_id").asText());
        for (String probe : List.of("anonymous_inbox", "anonymous_internal_introspection",
                "anonymous_root_internal_introspection", "anonymous_api_docs")) {
            assertThat(evidence.path("public_probes").path(probe).asInt()).isIn(401, 403, 404);
        }
        assertThat(evidence.path("public_probes").path("direct_tcp_5088").asText()).isEqualTo("connection_refused");
        assertThat(evidence.path("public_probes").path("gateway_public_health").asInt()).isEqualTo(200);
    }

    @Test void backendHasNoPublishedPortOrDirectTraefikRouter() throws Exception {
        Map<String, Object> compose = new Yaml().load(Files.readString(Path.of("docker-compose.yml")));
        var services = (Map<?, ?>) compose.get("services");
        var notifications = (Map<?, ?>) services.get("vg-ms-notifications");
        assertThat((List<?>) notifications.get("ports")).isEmpty();
        assertThat(((Map<?, ?>) notifications.get("labels")).get("traefik.enable")).isEqualTo("false");
        assertThat(((List<?>) notifications.get("expose")).contains("5088")).isTrue();
    }

    @Test void pinnedGatewayRoutesDoNotExposeInternalIntrospection() throws Exception {
        try (var metadata = getClass().getResourceAsStream("/contracts/gateway/upstream.json");
             var source = getClass().getResourceAsStream("/contracts/gateway/notifications-routes.yml")) {
            var upstream = new com.fasterxml.jackson.databind.ObjectMapper().readTree(metadata);
            assertThat(upstream.path("commit").asText()).matches("[0-9a-f]{40}");
            assertThat(java.util.HexFormat.of().formatHex(java.security.MessageDigest.getInstance("SHA-256")
                    .digest(source.readAllBytes()))).isEqualTo(upstream.path("excerpt_sha256").asText());
        }
        try (var resource = getClass().getResourceAsStream("/contracts/gateway/notifications-routes.yml")) {
            List<Map<String, Object>> routes = new Yaml().load(resource);
            assertThat(routes).hasSize(2);
            var parser = new PathPatternParser();
            var internal = PathContainer.parsePath("/api/v1/internal/mobile/session-introspections");
            for (var route : routes) {
                for (String predicate : (List<String>) route.get("predicates")) {
                    assertThat(predicate).startsWith("Path=");
                    assertThat(parser.parse(predicate.substring(5)).matches(internal)).isFalse();
                    assertThat(parser.parse(predicate.substring(5)).matches(PathContainer.parsePath("/actuator/health"))).isFalse();
                }
            }
        }
    }
}
