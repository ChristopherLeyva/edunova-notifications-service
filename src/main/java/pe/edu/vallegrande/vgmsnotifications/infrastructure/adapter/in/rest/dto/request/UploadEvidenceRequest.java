package pe.edu.vallegrande.vgmsnotifications.infrastructure.adapter.in.rest.dto.request;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import pe.edu.vallegrande.vgmsnotifications.domain.model.EvidencePolicy;

public record UploadEvidenceRequest(
        @NotBlank @Size(max = EvidencePolicy.MAX_FILENAME_LENGTH) String filename,
        @NotBlank String contentType,
        @NotNull @Size(min = 1, max = EvidencePolicy.MAX_BYTES) byte[] content) {

    /** El arreglo de bytes se compara por contenido, no por referencia. */
    @Override
    public boolean equals(Object other) {
        return other instanceof UploadEvidenceRequest that
                && java.util.Objects.equals(filename, that.filename)
                && java.util.Objects.equals(contentType, that.contentType)
                && java.util.Arrays.equals(content, that.content);
    }

    @Override
    public int hashCode() {
        return 31 * java.util.Objects.hash(filename, contentType) + java.util.Arrays.hashCode(content);
    }

    /** No imprime el contenido del archivo, solo su tamaño. */
    @Override
    public String toString() {
        return "UploadEvidenceRequest[filename=" + filename + ", contentType=" + contentType
                + ", bytes=" + (content == null ? 0 : content.length) + "]";
    }
}
