package pe.edu.vallegrande.vgmsnotifications.infrastructure.adapter.in.rest.controller;

import io.swagger.v3.oas.annotations.Operation;
import pe.edu.vallegrande.vgmsnotifications.infrastructure.config.ValidUuid;
import jakarta.validation.constraints.NotNull;
import java.util.UUID;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.Size;
import org.springframework.web.bind.annotation.*;
import pe.edu.vallegrande.vgmsnotifications.domain.port.in.GetConversationContextUseCase;
import pe.edu.vallegrande.vgmsnotifications.infrastructure.adapter.in.rest.dto.response.*;
import pe.edu.vallegrande.vgmsnotifications.infrastructure.adapter.in.rest.mapper.ConversationContextRestMapper;
import reactor.core.publisher.Mono;

// Spring WebFlux 6.1+ validates constrained handler parameters natively (no AOP @Validated).
@RestController
@RequestMapping("/api/v1/notifications/conversations")
public class ConversationContextRest {
    private final GetConversationContextUseCase useCase;
    private final ConversationContextRestMapper mapper;
    public ConversationContextRest(GetConversationContextUseCase useCase, ConversationContextRestMapper mapper) {
        this.useCase = useCase; this.mapper = mapper;
    }
    @Operation(summary = "Institution")
    @GetMapping("/institution")
    public Mono<InstitutionContextResponse> institution() {
        return useCase.getCurrentInstitution().map(mapper::toResponse);
    }
    @Operation(summary = "Profile")
    @GetMapping("/profile")
    public Mono<ConversationContextResponse> profile() {
        return useCase.getCurrentProfile().map(mapper::toResponse);
    }

    @Operation(summary = "Participants")
    @GetMapping("/participants")
    public Mono<ConversationContextResponse> participants(@RequestParam(name = "q", required = false) @Size(max = pe.edu.vallegrande.vgmsnotifications.domain.model.ConversationAccessPolicy.MAX_DIRECTORY_QUERY_LENGTH) @jakarta.validation.constraints.Pattern(regexp = "[^\\p{Cc}]*") String q,
            @RequestParam(name = "limit", defaultValue = "" + pe.edu.vallegrande.vgmsnotifications.domain.model.ConversationAccessPolicy.MAX_DIRECTORY_RESULTS) @Min(1) @Max(pe.edu.vallegrande.vgmsnotifications.domain.model.ConversationAccessPolicy.MAX_DIRECTORY_RESULTS) int limit) {
        return useCase.getDirectory(q, limit).map(mapper::toResponse);
    }
    @Operation(summary = "Context")
    @GetMapping("/{id}/context")
    public Mono<ConversationContextResponse> context(@PathVariable @NotNull @ValidUuid UUID id) {
        return useCase.getContext(id).map(mapper::toResponse);
    }
}
