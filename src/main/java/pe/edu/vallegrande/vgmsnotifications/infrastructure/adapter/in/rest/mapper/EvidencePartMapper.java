package pe.edu.vallegrande.vgmsnotifications.infrastructure.adapter.in.rest.mapper;

import org.springframework.core.io.buffer.DataBufferLimitException;
import org.springframework.core.io.buffer.DataBufferUtils;
import org.springframework.http.MediaType;
import org.springframework.http.codec.multipart.FilePart;
import pe.edu.vallegrande.vgmsnotifications.domain.exception.InvalidNotificationException;
import pe.edu.vallegrande.vgmsnotifications.domain.model.EvidencePolicy;
import pe.edu.vallegrande.vgmsnotifications.infrastructure.adapter.in.rest.dto.request.UploadEvidenceRequest;
import pe.edu.vallegrande.vgmsnotifications.infrastructure.exception.custom.EvidenceReadLimitException;
import reactor.core.publisher.Mono;

/** Maps the multipart transport to bounded bytes; the use case validates the evidence. */
public final class EvidencePartMapper {
    private EvidencePartMapper() { }

    public static Mono<UploadEvidenceRequest> toContent(FilePart file) {
        if (file.filename().isBlank()) {
            return Mono.error(new InvalidNotificationException("El archivo debe tener nombre"));
        }
        MediaType mediaType = file.headers().getContentType();
        if (mediaType != null && !mediaType.isConcrete()) {
            return Mono.error(new InvalidNotificationException("El tipo de contenido debe ser concreto"));
        }
        String contentType = mediaType == null ? MediaType.APPLICATION_OCTET_STREAM_VALUE : mediaType.toString();
        return DataBufferUtils.join(file.content(), EvidencePolicy.MAX_BYTES)
                .map(buffer -> {
                    try {
                        if (buffer.readableByteCount() == 0) {
                            throw new InvalidNotificationException("El archivo está vacío");
                        }
                        byte[] bytes = new byte[buffer.readableByteCount()];
                        buffer.read(bytes);
                        return new UploadEvidenceRequest(file.filename(), contentType, bytes);
                    } finally {
                        DataBufferUtils.release(buffer);
                    }
                })
                .switchIfEmpty(Mono.error(new InvalidNotificationException("El archivo está vacío")))
                .onErrorMap(DataBufferLimitException.class, EvidenceReadLimitException::new);
    }
}
