package pe.edu.vallegrande.vgmsnotifications.infrastructure.adapter.out.client;

import static org.assertj.core.api.Assertions.assertThat;
import static org.junit.jupiter.api.Assertions.assertThrows;
import java.nio.file.Files;
import java.nio.file.Path;
import java.net.URLClassLoader;
import java.time.Instant;
import java.util.List;
import java.util.UUID;
import java.lang.reflect.InvocationTargetException;
import javax.tools.ToolProvider;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.springframework.http.HttpStatus;
import org.springframework.mock.http.server.reactive.MockServerHttpRequest;
import org.springframework.web.server.ResponseStatusException;
import org.springframework.web.reactive.function.client.ClientResponse;
import org.springframework.web.reactive.function.client.WebClient;
import pe.edu.vallegrande.vgmsnotifications.infrastructure.adapter.out.client.academic.AcademicClientAdapter;
import reactor.core.publisher.Mono;
import reactor.test.StepVerifier;

/** Runs the pinned Academic receiver's actual verifier, not a substitute implementation. */
class AcademicReceiverAuthenticationContractTest {
    @TempDir static Path directory;
    private static Class<?> signature;
    private static URLClassLoader loader;
    private static Object authentication;
    private static final String SECRET = UUID.randomUUID().toString() + UUID.randomUUID();
    private static final String PATH = "/internal/api/v1/academic/context";

    @BeforeAll static void compileThePinnedReceiver() throws Exception {
        verifyPinnedSources();
        var compiler = ToolProvider.getSystemJavaCompiler();
        assertThat(compiler).as("A JDK is required to compile the provider contract").isNotNull();
        var files = new java.util.ArrayList<String>();
        for (String name : List.of("LifecycleSignature", "AcademicContextAuthentication")) {
            Path target = directory.resolve(name + ".java");
            try (var input = AcademicReceiverAuthenticationContractTest.class.getResourceAsStream("/contracts/academic/" + name + ".java.txt")) {
                assertThat(input).isNotNull();Files.copy(input, target);
            }
            files.add(target.toString());
        }
        String classpath = System.getProperty("surefire.test.class.path", System.getProperty("java.class.path"));
        var arguments = new java.util.ArrayList<>(List.of("-proc:none", "-classpath", classpath, "-d", directory.toString()));
        arguments.addAll(files);
        assertThat(compiler.run(null, null, null, arguments.toArray(String[]::new))).isZero();
        loader = new URLClassLoader(new java.net.URL[]{directory.toUri().toURL()}, AcademicReceiverAuthenticationContractTest.class.getClassLoader());
        signature = loader.loadClass("pe.edu.vallegrande.vgmsacademic.infrastructure.security.LifecycleSignature");
        authentication = loader.loadClass("pe.edu.vallegrande.vgmsacademic.infrastructure.security.AcademicContextAuthentication")
                .getConstructor(String.class).newInstance(SECRET);
    }

    private static void verifyPinnedSources() throws Exception {
        try (var input = AcademicReceiverAuthenticationContractTest.class.getResourceAsStream("/contracts/academic/upstream.json")) {
            assertThat(input).isNotNull();
            var metadata = new com.fasterxml.jackson.databind.ObjectMapper().readTree(input);
            assertThat(metadata.path("digestAlgorithm").asText()).isEqualTo("SHA-256");
            assertThat(metadata.path("files").size()).isEqualTo(3);
            for (var file : metadata.path("files")) {
                String name = Path.of(file.path("path").asText()).getFileName().toString();
                try (var source = AcademicReceiverAuthenticationContractTest.class.getResourceAsStream("/contracts/academic/" + name + ".txt")) {
                    assertThat(source).as("Pinned provider source %s", name).isNotNull();
                    String actual = java.util.HexFormat.of().formatHex(
                            java.security.MessageDigest.getInstance("SHA-256").digest(source.readAllBytes()));
                    assertThat(actual).as("Provider source digest for %s", name).isEqualTo(file.path("digest").asText());
                }
            }
        }
    }

    @org.junit.jupiter.api.AfterAll static void closeProviderLoader() throws Exception {
        if (loader != null) loader.close();
    }

    @org.junit.jupiter.params.ParameterizedTest
    @org.junit.jupiter.params.provider.ValueSource(booleans = {false, true})
    void actualReceiverAcceptsTheClientCredentialAndBoundsItToTheSignedTenant(boolean oidcCaller) {
        UUID tenant = UUID.randomUUID();
        var builder = WebClient.builder().exchangeFunction(request -> {
            try {
                assertThat(request.headers().getFirst("Authorization")).isEqualTo(oidcCaller ? "Bearer verified-oidc" : null);
                var incoming = MockServerHttpRequest.get(request.url().toString()).headers(request.headers()).build();
                Object actualTenant = authentication.getClass().getMethod("requireSignedTenant", org.springframework.http.server.reactive.ServerHttpRequest.class)
                        .invoke(authentication, incoming);
                assertThat(actualTenant).isEqualTo(tenant);
                String response = "{\"tenantId\":\"" + tenant + "\",\"years\":[],\"grades\":[],\"sections\":[]}";
                return Mono.just(ClientResponse.create(HttpStatus.OK).header("Content-Type", "application/json").body(response).build());
            } catch (ReflectiveOperationException failure) {return Mono.error(failure);}
        });
        var query = new AcademicClientAdapter(builder, "http://academic.invalid", SECRET).getCatalog(tenant);
        if (oidcCaller) {
            var jwt = org.springframework.security.oauth2.jwt.Jwt.withTokenValue("verified-oidc").header("alg", "RS256")
                    .subject(UUID.randomUUID().toString()).claim("tenant_id", tenant.toString()).build();
            query = query.contextWrite(org.springframework.security.core.context.ReactiveSecurityContextHolder.withAuthentication(
                    new org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationToken(jwt, List.of())));
        }
        StepVerifier.create(query).expectNextCount(1).verifyComplete();
    }

    @Test void actualReceiverRejectsForgedExpiredAndTenantTamperedSignatures() throws Exception {
        long now = Instant.now().getEpochSecond();
        String query = "tenantId=" + UUID.randomUUID();
        var sign = signature.getMethod("sign", String.class, String.class, String.class, long.class);
        var verify = signature.getMethod("verify", String.class, String.class, String.class, String.class, String.class, long.class);
        String valid = (String) sign.invoke(null, SECRET, PATH, query, now);
        assertThat(verify.invoke(null, SECRET, PATH, query, Long.toString(now), valid, now)).isEqualTo(true);
        assertThat(verify.invoke(null, SECRET, PATH, "tenantId=" + UUID.randomUUID(), Long.toString(now), valid, now)).isEqualTo(false);
        assertThat(verify.invoke(null, SECRET, "/another/path", query, Long.toString(now), valid, now)).isEqualTo(false);
        assertThat(verify.invoke(null, SECRET, PATH, query, Long.toString(now), valid, now + 61)).isEqualTo(false);
        assertThat(verify.invoke(null, UUID.randomUUID().toString(), PATH, query, Long.toString(now), valid, now)).isEqualTo(false);
        assertThat(verify.invoke(null, SECRET, PATH, query, Long.toString(now), "0".repeat(64), now)).isEqualTo(false);
        var incoming = MockServerHttpRequest.get(PATH + "?" + query).build();
        var failure = assertThrows(InvocationTargetException.class, () -> authentication.getClass()
                .getMethod("requireSignedTenant", org.springframework.http.server.reactive.ServerHttpRequest.class).invoke(authentication, incoming));
        assertThat(failure.getCause()).isInstanceOf(ResponseStatusException.class);
        assertThat(((ResponseStatusException) failure.getCause()).getStatusCode()).isEqualTo(HttpStatus.UNAUTHORIZED);
    }
}
