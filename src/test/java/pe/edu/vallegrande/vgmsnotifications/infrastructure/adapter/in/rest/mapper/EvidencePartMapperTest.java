package pe.edu.vallegrande.vgmsnotifications.infrastructure.adapter.in.rest.mapper;

import org.junit.jupiter.api.Test;
import org.springframework.core.io.buffer.DefaultDataBufferFactory;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.codec.multipart.FilePart;
import pe.edu.vallegrande.vgmsnotifications.domain.model.EvidencePolicy;
import pe.edu.vallegrande.vgmsnotifications.infrastructure.exception.custom.EvidenceReadLimitException;
import reactor.core.publisher.Flux;
import reactor.test.StepVerifier;
import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.*;

class EvidencePartMapperTest {
    private FilePart file(byte[] data) {
        FilePart part = mock(FilePart.class);
        HttpHeaders headers = new HttpHeaders();
        headers.setContentType(MediaType.APPLICATION_PDF);
        when(part.headers()).thenReturn(headers);
        when(part.filename()).thenReturn("evidencia.pdf");
        when(part.content()).thenReturn(Flux.just(DefaultDataBufferFactory.sharedInstance.wrap(data)));
        return part;
    }

    @Test
    void mapsMultipartBytesWithoutChangingTheAttachment() {
        byte[] content = {1, 2, 3};
        StepVerifier.create(EvidencePartMapper.toContent(file(content))).assertNext(value -> {
            assertThat(value.content()).containsExactly(content);
            assertThat(value.filename()).isEqualTo("evidencia.pdf");
            assertThat(value.contentType()).isEqualTo("application/pdf");
        }).verifyComplete();
    }

    @Test
    void stopsReadingOversizedMultipartContentAtTheTransportBoundary() {
        StepVerifier.create(EvidencePartMapper.toContent(file(new byte[EvidencePolicy.MAX_BYTES + 1])))
                .expectError(EvidenceReadLimitException.class).verify();
    }
    @Test
    void rejectsEmptyMultipartContent() {
        StepVerifier.create(EvidencePartMapper.toContent(file(new byte[0])))
                .expectError(pe.edu.vallegrande.vgmsnotifications.domain.exception.InvalidNotificationException.class).verify();
    }
}
