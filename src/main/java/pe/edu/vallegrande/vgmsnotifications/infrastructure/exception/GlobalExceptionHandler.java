package pe.edu.vallegrande.vgmsnotifications.infrastructure.exception;

import com.fasterxml.jackson.databind.JavaType;
import com.fasterxml.jackson.databind.ObjectMapper;
import jakarta.validation.ConstraintViolationException;
import java.util.List;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.dao.DataAccessResourceFailureException;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.bind.support.WebExchangeBindException;
import org.springframework.web.method.annotation.HandlerMethodValidationException;
import org.springframework.web.server.ResponseStatusException;
import org.springframework.web.server.ServerWebInputException;
import pe.edu.vallegrande.vgmsnotifications.domain.exception.*;
import pe.edu.vallegrande.vgmsnotifications.infrastructure.adapter.in.rest.dto.response.CustomErrorResponse;
import pe.edu.vallegrande.vgmsnotifications.infrastructure.exception.custom.EvidenceReadLimitException;
import reactor.core.publisher.Mono;

/** Two response shapes: public field validation, or a typed public operation error. */
@RestControllerAdvice
public class GlobalExceptionHandler {
    private static final Logger log = LoggerFactory.getLogger(GlobalExceptionHandler.class);
    private final ObjectMapper wireNames = new ObjectMapper();

    @ExceptionHandler({WebExchangeBindException.class, HandlerMethodValidationException.class,
            ConstraintViolationException.class})
    public Mono<ResponseEntity<CustomErrorResponse>> handleValidation(Exception error) {
        List<CustomErrorResponse.FieldError> fields;
        if (error instanceof WebExchangeBindException binding) {
            fields = binding.getFieldErrors().stream().map(field -> new CustomErrorResponse.FieldError(
                    wireFieldName(binding.getBindingResult().getTarget(), field.getField()), publicValidationMessage(field))).toList();
        } else if (error instanceof HandlerMethodValidationException parameters) {
            fields = parameters.getAllValidationResults().stream().flatMap(result -> {
                if (result instanceof org.springframework.validation.method.ParameterErrors binding) {
                    return binding.getFieldErrors().stream().map(field -> new CustomErrorResponse.FieldError(
                            wireFieldName(binding.getArgument(), field.getField()), publicValidationMessage(field)));
                }
                var parameter = result.getMethodParameter();
                var query = parameter.getParameterAnnotation(RequestParam.class);
                String name = query == null ? "request" : !query.name().isBlank() ? query.name()
                        : !query.value().isBlank() ? query.value() : "request";
                return result.getResolvableErrors().stream().map(ignored -> new CustomErrorResponse.FieldError(
                        name == null ? "request" : name, "El valor está fuera del rango permitido"));
            }).toList();
        } else {
            fields = List.of(new CustomErrorResponse.FieldError("request", "Revise los parámetros enviados"));
        }
        log.warn("Request validation failed: {} field errors", fields.size());
        return Mono.just(ResponseEntity.status(HttpStatus.UNPROCESSABLE_ENTITY).body(CustomErrorResponse
                .of(HttpStatus.UNPROCESSABLE_ENTITY.value(), HttpStatus.UNPROCESSABLE_ENTITY.name(), "Error de validación en los datos enviados").withFieldErrors(fields)));
    }

    /** Constraint templates and arguments are never trusted as public response text. */
    private String publicValidationMessage(org.springframework.validation.FieldError field) {
        String code = field.getCode();
        if (code == null) return "El valor enviado no es válido";
        return switch (code) {
            case "NotNull", "NotBlank", "NotEmpty" -> "Este campo es obligatorio";
            case "Size", "Length" -> "La longitud del valor no está permitida";
            case "Pattern", "Email", "ValidUuid" -> "El formato del valor no es válido";
            case "Min", "Max", "DecimalMin", "DecimalMax", "Positive", "PositiveOrZero",
                    "Negative", "NegativeOrZero", "Digits" -> "El valor está fuera del rango permitido";
            case "Past", "PastOrPresent", "Future", "FutureOrPresent" -> "La fecha no está permitida";
            default -> "El valor enviado no es válido";
        };
    }

    /** Resolve every nested segment through Jackson; unknown Java names never become public fields. */
    private String wireFieldName(Object target, String path) {
        if (target == null) return "request";
        JavaType type = wireNames.constructType(target.getClass());
        StringBuilder result = new StringBuilder();
        for (String segment : path.split("\\.")) {
            int bracket = segment.indexOf('[');
            String internal = bracket < 0 ? segment : segment.substring(0, bracket);
            var property = wireNames.getDeserializationConfig().introspect(type).findProperties().stream()
                    .filter(value -> internal.equals(value.getInternalName())).findFirst();
            if (property.isEmpty()) return "request";
            if (!result.isEmpty()) result.append('.');
            result.append(property.get().getName());
            type = property.get().getPrimaryType();
            if (bracket >= 0) {
                String index = segment.substring(bracket);
                if (!index.matches("\\[\\d+\\]")) return "request";
                result.append(index);
                if (type.getContentType() != null) type = type.getContentType();
            }
        }
        return result.toString();
    }

    @ExceptionHandler(Exception.class)
    public Mono<ResponseEntity<CustomErrorResponse>> handleException(Exception error) {
        HttpStatus status = statusOf(error);
        if (status.is5xxServerError()) log.error("Operation failed: status={} errorType={}", status.value(), error.getClass().getSimpleName(), safeDiagnostic(error));
        else log.warn("Operation rejected: status={} errorType={}", status.value(), error.getClass().getSimpleName(), safeDiagnostic(error));
        return Mono.just(ResponseEntity.status(status).body(CustomErrorResponse.of(
                status.value(), status.name(), publicMessage(error, status))));
    }

    private HttpStatus statusOf(Exception error) {
        return switch (error) {
            case DataIntegrityViolationException ignored -> HttpStatus.CONFLICT;
            case DataAccessResourceFailureException ignored -> HttpStatus.SERVICE_UNAVAILABLE;
            case AccessDeniedException ignored -> HttpStatus.FORBIDDEN;
            case DependencyFailureException ignored -> HttpStatus.BAD_GATEWAY;
            case DependencyUnavailableException ignored -> HttpStatus.SERVICE_UNAVAILABLE;
            case NotificationNotFoundException ignored -> HttpStatus.NOT_FOUND;
            case DeviceNotRegisteredException ignored -> HttpStatus.NOT_FOUND;
            case UnauthenticatedException ignored -> HttpStatus.UNAUTHORIZED;
            case AccessRequestException ignored -> HttpStatus.UNAUTHORIZED;
            case SessionExpiredException ignored -> HttpStatus.UNAUTHORIZED;
            case BusinessException business -> switch (business.reason()) {
                case ACCESS_DENIED -> HttpStatus.FORBIDDEN;
                case CONFLICT -> HttpStatus.CONFLICT;
                default -> HttpStatus.UNPROCESSABLE_ENTITY;
            };
            case InvalidNotificationException ignored -> HttpStatus.UNPROCESSABLE_ENTITY;
            case IllegalArgumentException ignored -> HttpStatus.BAD_REQUEST;
            case EvidenceReadLimitException ignored -> HttpStatus.UNPROCESSABLE_ENTITY;
            case ServerWebInputException ignored -> HttpStatus.BAD_REQUEST;
            case ResponseStatusException http -> {
                HttpStatus resolved = HttpStatus.resolve(http.getStatusCode().value());
                yield resolved == null ? HttpStatus.BAD_REQUEST : resolved;
            }
            default -> HttpStatus.INTERNAL_SERVER_ERROR;
        };
    }

    private String publicMessage(Exception error, HttpStatus status) {
        if (error instanceof BusinessException && status == HttpStatus.UNPROCESSABLE_ENTITY) return "Los datos no cumplen las reglas de la operación";
        if (error instanceof DataIntegrityViolationException) return "Conflicto con datos existentes. Verifique que el recurso no este duplicado.";
        if (error instanceof DataAccessResourceFailureException) return "Servicio de base de datos no disponible. Intente más tarde.";
        if (error instanceof AccessDeniedException) return "No tiene permisos para realizar esta operacion.";
        return switch (status) {
            case UNAUTHORIZED -> "Se requiere una sesión válida";
            case FORBIDDEN -> "No tiene permisos para realizar esta operación";
            case NOT_FOUND -> "Recurso no encontrado";
            case CONFLICT -> "La operación entra en conflicto con el estado actual";
            case BAD_GATEWAY, SERVICE_UNAVAILABLE -> "Un servicio necesario no está disponible. Intente más tarde";
            case INTERNAL_SERVER_ERROR -> "Error interno";
            default -> "Entrada inválida";
        };
    }

    /** Keeps diagnostic locations and cause types while excluding untrusted messages. */
    public static Throwable safeDiagnostic(Throwable error) {
        return copyDiagnostic(error, 0);
    }

    private static Throwable copyDiagnostic(Throwable error, int depth) {
        if (error == null || depth >= 8) return null;
        var diagnostic = new RuntimeException(error.getClass().getName(), copyDiagnostic(error.getCause(), depth + 1));
        diagnostic.setStackTrace(error.getStackTrace());
        for (Throwable suppressed : error.getSuppressed()) {
            Throwable safe = copyDiagnostic(suppressed, depth + 1);
            if (safe != null) diagnostic.addSuppressed(safe);
        }
        return diagnostic;
    }

}
