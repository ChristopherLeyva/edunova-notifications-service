package pe.edu.vallegrande.vgmsnotifications.infrastructure.adapter.in.rest.controller;

import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.core.io.ByteArrayResource;
import org.springframework.http.MediaType;
import org.springframework.http.client.MultipartBodyBuilder;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.authority.AuthorityUtils;
import org.springframework.security.core.context.ReactiveSecurityContextHolder;
import org.springframework.test.web.reactive.server.WebTestClient;
import pe.edu.vallegrande.vgmsnotifications.domain.port.in.ManageJustificationUseCase;
import pe.edu.vallegrande.vgmsnotifications.domain.port.out.CallerClientPort;
import pe.edu.vallegrande.vgmsnotifications.infrastructure.config.EvidenceUploadHttpMessageReader;
import pe.edu.vallegrande.vgmsnotifications.infrastructure.exception.GlobalExceptionHandler;
import pe.edu.vallegrande.vgmsnotifications.infrastructure.security.NotificationsAccessPolicy;
import reactor.core.publisher.Mono;

import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

class JustificationEvidenceRestTest {
    private final UUID parentId = UUID.randomUUID();
    private final ManageJustificationUseCase useCase = mock(ManageJustificationUseCase.class);
    private WebTestClient client;

    @BeforeEach
    void setUp() {
        var policy = new NotificationsAccessPolicy(mock(CallerClientPort.class));
        var authentication = new UsernamePasswordAuthenticationToken(parentId.toString(), "",
                AuthorityUtils.createAuthorityList("ROLE_PARENT"));
        client = WebTestClient.bindToController(new JustificationRest(useCase, policy))
                .controllerAdvice(new GlobalExceptionHandler())
                .httpMessageCodecs(codecs -> codecs.customCodecs().register(new EvidenceUploadHttpMessageReader()))
                .webFilter((exchange, chain) -> chain.filter(exchange)
                        .contextWrite(ReactiveSecurityContextHolder.withAuthentication(authentication)))
                .build();
    }

    @Test
    void trustedInstitutionalIdentityTakesPrecedenceOverTheKeycloakSubject() {
        UUID subject = UUID.randomUUID(), institutional = UUID.randomUUID();
        var authentication = new UsernamePasswordAuthenticationToken(subject.toString(), "",
                AuthorityUtils.createAuthorityList("ROLE_PARENT"));
        when(useCase.listEligibleAbsences(institutional)).thenReturn(Mono.just(java.util.List.of()));
        var controller = new JustificationRest(useCase, new NotificationsAccessPolicy(mock(CallerClientPort.class)));
        reactor.test.StepVerifier.create(controller.listEligibleAbsences()
                .contextWrite(context -> context.put(pe.edu.vallegrande.vgmsnotifications.infrastructure.security.RequestUser.KEY, institutional))
                .contextWrite(ReactiveSecurityContextHolder.withAuthentication(authentication)))
                .expectNext(java.util.List.of()).verifyComplete();
        verify(useCase).listEligibleAbsences(institutional);
        verify(useCase, never()).listEligibleAbsences(subject);
    }

    @Test
    void existingMultipartFileContractReachesTheUseCase() {
        when(useCase.uploadEvidence(eq(parentId), eq("proof.pdf"), eq("application/pdf"), any(byte[].class)))
                .thenReturn(Mono.just("https://school.example/proof.pdf"));
        client.post().uri("/api/v1/mobile/justifications/evidence").bodyValue(multipart("proof.pdf", new byte[]{1, 2}))
                .exchange().expectStatus().isOk()
                .expectBody().jsonPath("$.success").isEqualTo("true");
        verify(useCase).uploadEvidence(eq(parentId), eq("proof.pdf"), eq("application/pdf"),
                argThat(bytes -> bytes.length == 2));
    }

    @Test
    void beanValidationRejectsLongFilenamesBeforeTheUseCase() {
        client.post().uri("/api/v1/mobile/justifications/evidence")
                .bodyValue(multipart("a".repeat(256) + ".pdf", new byte[]{1}))
                .exchange().expectStatus().isEqualTo(422)
                .expectBody().jsonPath("$.fieldErrors[0].field").isEqualTo("filename");
        verifyNoInteractions(useCase);
    }

    @Test
    void emptyFileIsRejectedBeforeTheUseCase() {
        client.post().uri("/api/v1/mobile/justifications/evidence").bodyValue(multipart("proof.pdf", new byte[0]))
                .exchange().expectStatus().isEqualTo(422);
        verifyNoInteractions(useCase);
    }

    @Test
    void missingFileIsRejectedBeforeTheUseCase() {
        var parts = new MultipartBodyBuilder();
        parts.part("other", "value");
        client.post().uri("/api/v1/mobile/justifications/evidence").bodyValue(parts.build())
                .exchange().expectStatus().isEqualTo(422);
        verifyNoInteractions(useCase);
    }

    private org.springframework.util.MultiValueMap<String, org.springframework.http.HttpEntity<?>> multipart(
            String filename, byte[] bytes) {
        var parts = new MultipartBodyBuilder();
        parts.part("file", new ByteArrayResource(bytes)).filename(filename).contentType(MediaType.APPLICATION_PDF);
        return parts.build();
    }
}
