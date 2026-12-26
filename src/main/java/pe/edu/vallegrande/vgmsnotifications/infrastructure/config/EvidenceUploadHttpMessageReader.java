package pe.edu.vallegrande.vgmsnotifications.infrastructure.config;

import java.util.List;
import org.springframework.core.ResolvableType;
import org.springframework.http.MediaType;
import org.springframework.http.ReactiveHttpInputMessage;
import org.springframework.http.codec.HttpMessageReader;
import org.springframework.http.codec.multipart.DefaultPartHttpMessageReader;
import org.springframework.http.codec.multipart.FilePart;
import org.springframework.http.codec.multipart.MultipartHttpMessageReader;
import org.springframework.http.codec.multipart.Part;
import org.springframework.util.MultiValueMap;
import pe.edu.vallegrande.vgmsnotifications.domain.exception.InvalidNotificationException;
import pe.edu.vallegrande.vgmsnotifications.domain.model.EvidencePolicy;
import pe.edu.vallegrande.vgmsnotifications.infrastructure.adapter.in.rest.dto.request.UploadEvidenceRequest;
import pe.edu.vallegrande.vgmsnotifications.infrastructure.adapter.in.rest.mapper.EvidencePartMapper;
import reactor.core.publisher.Flux;
import reactor.core.publisher.Mono;
import java.util.Map;

/** Binds the existing multipart file contract to a DTO validated by WebFlux. */
public final class EvidenceUploadHttpMessageReader implements HttpMessageReader<UploadEvidenceRequest> {
    private final MultipartHttpMessageReader multipartReader;

    public EvidenceUploadHttpMessageReader() {
        var partReader = new DefaultPartHttpMessageReader();
        partReader.setMaxDiskUsagePerPart(EvidencePolicy.MAX_BYTES);
        multipartReader = new MultipartHttpMessageReader(partReader);
    }

    @Override
    public List<MediaType> getReadableMediaTypes() {
        return List.of(MediaType.MULTIPART_FORM_DATA);
    }

    @Override
    public boolean canRead(ResolvableType elementType, MediaType mediaType) {
        return elementType.toClass() == UploadEvidenceRequest.class
                && (mediaType == null || MediaType.MULTIPART_FORM_DATA.isCompatibleWith(mediaType));
    }

    @Override
    public Flux<UploadEvidenceRequest> read(ResolvableType elementType, ReactiveHttpInputMessage message,
                                            Map<String, Object> hints) {
        return readMono(elementType, message, hints).flux();
    }

    @Override
    public Mono<UploadEvidenceRequest> readMono(ResolvableType elementType, ReactiveHttpInputMessage message,
                                                Map<String, Object> hints) {
        return multipartReader.readMono(ResolvableType.forClass(MultiValueMap.class), message, hints)
                .flatMap(parts -> Mono.usingWhen(Mono.just(parts), uploads -> {
                    if (!(uploads.getFirst("file") instanceof FilePart file)) {
                        return Mono.error(new InvalidNotificationException("Seleccione un archivo"));
                    }
                    return EvidencePartMapper.toContent(file);
                }, uploads -> Flux.fromIterable(uploads.values())
                        .flatMapIterable(values -> values)
                        .flatMap(Part::delete)
                        .then()));
    }
}
