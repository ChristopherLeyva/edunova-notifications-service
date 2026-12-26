package pe.edu.vallegrande.vgmsnotifications.infrastructure.adapter.out.client.attendance;

import pe.edu.vallegrande.vgmsnotifications.domain.vo.ListWindow;
import pe.edu.vallegrande.vgmsnotifications.domain.port.out.AttendanceClientPort;
import pe.edu.vallegrande.vgmsnotifications.domain.model.AttendanceRecord;
import pe.edu.vallegrande.vgmsnotifications.domain.model.result.StudentAttendanceResult;
import pe.edu.vallegrande.vgmsnotifications.domain.exception.DependencyFailureException;
import pe.edu.vallegrande.vgmsnotifications.domain.exception.BusinessException;
import pe.edu.vallegrande.vgmsnotifications.domain.exception.NotificationNotFoundException;
import pe.edu.vallegrande.vgmsnotifications.infrastructure.adapter.out.client.attendance.dto.AttendanceResponse;
import pe.edu.vallegrande.vgmsnotifications.infrastructure.adapter.out.client.attendance.dto.AttendanceSummaryResponse;
import pe.edu.vallegrande.vgmsnotifications.infrastructure.adapter.out.client.attendance.dto.AttendanceUploadResponse;
import pe.edu.vallegrande.vgmsnotifications.infrastructure.adapter.out.client.attendance.mapper.AttendanceMapper;
import pe.edu.vallegrande.vgmsnotifications.infrastructure.config.DependencyClientConfig;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.core.io.ByteArrayResource;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Component;
import org.springframework.util.LinkedMultiValueMap;
import org.springframework.util.MultiValueMap;
import org.springframework.web.reactive.function.client.WebClient;
import reactor.core.publisher.Mono;

import java.time.Duration;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;

@Component
public class AttendanceClientAdapter implements AttendanceClientPort {

    private static final Duration TIMEOUT = Duration.ofSeconds(8);

    private final WebClient webClient;

    public AttendanceClientAdapter(WebClient.Builder webClientBuilder,
                                @Value("${services.attendance-url:http://vg-ms-attendance:5085}") String attendanceUrl,
                                @Value("${internal-secret:}") String internalSecret) {
        this.webClient = DependencyClientConfig.translateErrors(webClientBuilder.clone())
                .baseUrl(attendanceUrl)
                .defaultHeader("X-Internal-Request", "gateway")
                .defaultHeader("X-Internal-Secret", internalSecret)
                .filter(DependencyClientConfig.relayUserToken())
                .filter(DependencyClientConfig.relayMobileAttendanceToken())
                .filter(DependencyClientConfig.requireAttendanceCredential()).build();
    }

    @Override
    public Mono<AttendanceRecord> getAttendance(Long id, UUID actorUserId, String actorRole, String tenantId) {
        return webClient.get()
                .uri("/api/attendance/{id}", id)
                .header("X-User-Id", actorUserId.toString())
                .header("X-User-Role", safeRole(actorRole))
                .headers(h -> withTenant(h, tenantId))
                .retrieve()
                .onStatus(status -> status.value() == HttpStatus.NOT_FOUND.value(), response ->
                        response.releaseBody().thenReturn(new NotificationNotFoundException("Asistencia no encontrada")))
                .bodyToMono(AttendanceResponse.class)
                .transform(DependencyClientConfig::requireResponse)
                .map(AttendanceMapper::toDomain)
                .timeout(TIMEOUT)
                .onErrorResume(NotificationNotFoundException.class, e -> Mono.empty())
                .onErrorMap(DependencyClientConfig::translate);
    }

    @Override
    public Mono<List<AttendanceRecord>> getAbsencesByStudent(String studentId, UUID actorUserId, String actorRole, String tenantId) {
        return webClient.get()
                .uri(uriBuilder -> uriBuilder.path("/api/attendance/student/{studentId}")
                        .queryParam("limit", ListWindow.MAX_LIMIT)
                        .build(studentId))
                .header("X-User-Id", actorUserId.toString())
                .header("X-User-Role", safeRole(actorRole))
                .headers(h -> withTenant(h, tenantId))
                .retrieve()
                .bodyToFlux(AttendanceResponse.class)
                .map(AttendanceMapper::toDomain)
                .collectList()
                .timeout(TIMEOUT)
                .onErrorMap(DependencyClientConfig::translate);
    }

    @Override
    public Mono<StudentAttendanceResult> getStudentSummary(
            UUID studentId, LocalDate startDate, LocalDate endDate,
            UUID actorUserId, String actorRole, String tenantId) {
        return webClient.get()
                .uri(builder -> builder.path("/api/attendance/student/{id}/summary")
                        .queryParam("startDate", startDate).queryParam("endDate", endDate).build(studentId))
                .header("X-User-Id", actorUserId.toString())
                .header("X-User-Role", safeRole(actorRole))
                .headers(headers -> withTenant(headers, tenantId))
                .retrieve()
                .bodyToMono(AttendanceSummaryResponse.class)
                .map(AttendanceMapper::toSummary)
                .filter(summary -> studentId.equals(summary.studentId()))
                .switchIfEmpty(Mono.error(new DependencyFailureException("Attendance no confirmó el resumen del estudiante")))
                .timeout(TIMEOUT)
                .onErrorMap(DependencyClientConfig::translate);
    }

    @Override
    public Mono<Void> justify(Long attendanceId, String note, String evidenceUrl, String reason, UUID actorUserId, String actorRole, String tenantId) {
        return webClient.put()
                .uri("/api/attendance/{id}", attendanceId)
                .header("X-User-Id", actorUserId.toString())
                .header("X-User-Role", safeRole(actorRole))
                .headers(h -> withTenant(h, tenantId))
                .contentType(MediaType.APPLICATION_JSON)
                .bodyValue(AttendanceMapper.toRequest(note, evidenceUrl, reason))
                .retrieve()
                .toBodilessEntity()
                .timeout(TIMEOUT)
                .then()
                .onErrorMap(DependencyClientConfig::translate);
    }

    @Override
    public Mono<String> uploadEvidence(String filename, String contentType, byte[] content, UUID actorUserId, String actorRole, String tenantId) {
        MultiValueMap<String, Object> parts = new LinkedMultiValueMap<>();
        parts.add("file", new ByteArrayResource(content) {
            @Override
            public String getFilename() {
                return filename;
            }
        });
        return webClient.post()
                .uri("/api/attendance/upload")
                .header("X-User-Id", actorUserId.toString())
                .header("X-User-Role", safeRole(actorRole))
                .headers(h -> withTenant(h, tenantId))
                .contentType(MediaType.MULTIPART_FORM_DATA)
                .bodyValue(parts)
                .retrieve()
                .bodyToMono(AttendanceUploadResponse.class)
                .transform(DependencyClientConfig::requireResponse)
                .timeout(TIMEOUT)
                .flatMap(resp -> {
                    boolean success = Boolean.TRUE.equals(resp.success());
                    String url = resp.url();
                    if (success && url != null && !url.isBlank()) {
                        return Mono.just(url);
                    }
                    // Message not trusted from attendance: only the controlled public fallback crosses the boundary.
                    return Mono.error(new BusinessException("No se pudo subir la evidencia"));
                })
                .onErrorMap(DependencyClientConfig::translate);
    }

    /**
     * El rol lo declara quien entra. Solo se acepta un rol conocido del catalogo;
     * cualquier otra cosa cae a STUDENT para no reenviar un rol arbitrario al otro
     * servicio. ADMIN mantiene su acceso global.
     */
    private static String safeRole(String actorRole) {
        if (actorRole == null || actorRole.isBlank()) return "STUDENT";
        String r = actorRole.trim().toUpperCase(java.util.Locale.ROOT);
        return switch (r) {
            case "ADMIN", "DIRECTOR", "COORDINATOR", "SECRETARY",
                 "TEACHER", "AUXILIARY", "PARENT", "STUDENT" -> r;
            default -> "STUDENT";
        };
    }

    /** La sede viaja solo si el llamante la trae; sin ella attendance no acota. */
    private static void withTenant(org.springframework.http.HttpHeaders h, String tenantId) {
        if (tenantId != null && !tenantId.isBlank()) {
            h.set("X-Tenant-Id", tenantId.trim());
        }
    }
}
