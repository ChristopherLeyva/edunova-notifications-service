package pe.edu.vallegrande.vgmsnotifications.infrastructure;

import static org.assertj.core.api.Assertions.assertThat;

import com.fasterxml.jackson.databind.MapperFeature;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.SerializationFeature;
import com.fasterxml.jackson.databind.json.JsonMapper;
import com.tngtech.archunit.core.importer.ClassFileImporter;
import com.tngtech.archunit.core.importer.ImportOption;
import java.lang.reflect.Modifier;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.*;
import org.junit.jupiter.api.Test;
import org.springframework.data.r2dbc.convert.MappingR2dbcConverter;
import org.springframework.data.r2dbc.mapping.OutboundRow;
import org.springframework.data.r2dbc.mapping.R2dbcMappingContext;

/** Golden contracts captured before the English naming migration, including SQL values. */
class ContractCompatibilityTest {
    private static final String BASE = "pe.edu.vallegrande.vgmsnotifications.infrastructure.adapter";
    private final ObjectMapper json = JsonMapper.builder().findAndAddModules()
            .enable(MapperFeature.SORT_PROPERTIES_ALPHABETICALLY)
            .enable(SerializationFeature.ORDER_MAP_ENTRIES_BY_KEYS).build();

    @Test
    void allWireDtosAndSqlEntitiesKeepTheirPreMigrationContract() throws Exception {
        var snapshot = new TreeMap<String, String>();
        var classes = new ClassFileImporter().withImportOption(new ImportOption.DoNotIncludeTests())
                .importPackages(BASE);
        var mapping = new R2dbcMappingContext();
        var converter = new MappingR2dbcConverter(mapping);
        for (var imported : classes) {
            Class<?> type = imported.reflect();
            String name = type.getName();
            if (type.isInterface() || type.isEnum() || Modifier.isAbstract(type.getModifiers())) continue;
            if (type == pe.edu.vallegrande.vgmsnotifications.infrastructure.adapter.out.client.user.dto.UserApiResponse.class) continue;
            // New internal adapter representations are covered at their actual boundary;
            // they are not part of the historical HTTP/SQL baseline.
            if (Set.of(
                    BASE + ".out.client.security.dto.MobileTokenClaims",
                    BASE + ".out.client.security.dto.ServiceTokenResponse",
                    BASE + ".out.client.metrics.dto.MetricDescriptor",
                    BASE + ".in.rest.dto.request.UploadEvidenceRequest",
                    BASE + ".in.rest.dto.request.FamilyAttendanceSummaryRequest",
                    BASE + ".in.rest.dto.request.ConversationTitleRequest",
                    BASE + ".in.rest.dto.request.ConversationEditMessageRequest",
                    BASE + ".in.rest.dto.response.ConversationLifecycleResponse",
                    BASE + ".in.rest.dto.response.ConversationMessageLifecycleResponse",
                    BASE + ".out.client.user.dto.ConversationContactResponse",
                    BASE + ".out.client.user.dto.ConversationFamilyLinkResponse",
                    BASE + ".out.client.institution.dto.InstitutionResponse",
                    BASE + ".out.client.institution.dto.InstitutionEnvelope",
                    BASE + ".out.client.enrollment.dto.StudentEnrollmentContextResponse",
                    BASE + ".out.client.academic.dto.AcademicPeriodResponse",
                    BASE + ".out.client.academic.dto.AcademicGradeResponse",
                    BASE + ".out.client.academic.dto.AcademicSectionResponse",
                    BASE + ".out.client.academic.dto.AcademicCatalogResponse",
                    BASE + ".in.rest.dto.response.StudentAcademicContextResponse",
                    BASE + ".in.rest.dto.response.InstitutionContextResponse",
                    BASE + ".in.rest.dto.response.ConversationChildResponse",
                    BASE + ".in.rest.dto.response.ConversationParticipantResponse",
                    BASE + ".in.rest.dto.response.ConversationContextResponse").contains(name)) continue;
            if (name.contains(".dto.")) {
                Object fixture = fixture(type);
                String body = json.writeValueAsString(fixture);
                // Both directions matter: preserving only output keys can conceal broken setters.
                assertThat(json.readTree(json.writeValueAsString(json.readValue(body, type))))
                        .as("JSON round trip for %s", name).isEqualTo(json.readTree(body));
                snapshot.put("json." + name, digest(body));
            } else if (name.contains(".entity.")) {
                var entity = mapping.getRequiredPersistentEntity(type);
                var row = new OutboundRow();
                converter.write(fixture(type), row);
                var values = new TreeMap<String, Object>();
                row.forEach((column, value) -> values.put(column.getReference(), value.getValue()));
                if (type == pe.edu.vallegrande.vgmsnotifications.infrastructure.adapter.out.persistence.postgres.entity.BroadcastMessageEntity.class) {
                    // The additive replay column has its own contract. Keep checking all historical columns.
                    assertThat(values.remove("idempotency_key")).isEqualTo("contract-fixture");
                }
                if (type == pe.edu.vallegrande.vgmsnotifications.infrastructure.adapter.out.persistence.postgres.entity.MobileAccessRequestEntity.class) {
                    // Additive tenant column used to scope director approvals; historical columns stay checked.
                    assertThat(values.remove("institution_id"))
                            .isEqualTo(UUID.fromString("12345678-1234-4234-8234-123456789abc"));
                }
                // Normalize only deliberately migrated columns before comparing to the historical baseline.
                switch (entity.getTableName().getReference()) {
                    case "notification_queue" -> {
                        normalizeColumn(values, "recipient_id", "destinatario_id");
                        normalizeColumn(values, "channel", "canal");
                        normalizeColumn(values, "priority", "prioridad");
                    }
                    case "notification_history" -> {
                        normalizeColumn(values, "recipient_id", "destinatario_id");
                        normalizeColumn(values, "channel", "canal");
                    }
                    default -> { }
                }
                if (Set.of("notification_queue", "notification_history", "notification_inbox",
                        "broadcast_messages").contains(entity.getTableName().getReference())) {
                    normalizeColumn(values, "notification_type", "tipo");
                }
                snapshot.put("sql." + name,
                        digest(entity.getTableName().getReference() + ":" + json.writeValueAsString(values)));
            }
        }
        // These wire contracts moved to the application layer without changing their JSON contract.
        for (Class<?> type : List.of(
                pe.edu.vallegrande.vgmsnotifications.application.dto.request.BroadcastSendRequest.class,
                pe.edu.vallegrande.vgmsnotifications.application.dto.response.BroadcastResponse.class)) {
            String body = json.writeValueAsString(fixture(type));
            assertThat(json.readTree(json.writeValueAsString(json.readValue(body, type))))
                    .as("JSON round trip for %s", type.getName()).isEqualTo(json.readTree(body));
            String historicalPackage = type.getSimpleName().endsWith("Request") ? "request" : "response";
            snapshot.put("json." + BASE + ".in.rest.dto." + historicalPackage + "." + type.getSimpleName(), digest(body));
        }
        var baseline = new Properties();
        try (var stream = getClass().getResourceAsStream("/contract-baseline.properties")) {
            assertThat(stream).as("Committed pre-migration baseline").isNotNull();
            baseline.load(stream);
        }
        // Retired shared-secret adapter DTO; no public REST contract used this representation.
        baseline.remove("json." + BASE + ".out.client.user.dto.ParentAuthorizationContextResponse");
        // Nuevos contratos aditivos del resumen familiar: no sustituyen ni cambian
        // los contratos preexistentes. Se conserva intacta la baseline histórica.
        snapshot.remove("json." + BASE + ".in.rest.dto.response.StudentAttendanceResponse");
        snapshot.remove("json." + BASE + ".out.client.attendance.dto.AttendanceSummaryResponse");
        // The new internal introspection endpoint is additive and is verified by SecurityConfigTest.
        // It cannot have existed in the pre-migration baseline; historical entries remain unchanged.
        snapshot.remove("json." + BASE + ".in.rest.dto.request.IntrospectMobileSessionRequest");
        snapshot.remove("json." + BASE + ".in.rest.dto.response.MobileSessionIdentityResponse");
        // These explicit contracts replace map bodies; dedicated JSON tests cover their shape.
        for (String name : List.of("request.EventPayloadRequest", "request.IngestNotificationEventRequest", "response.EvidenceUploadResponse", "response.ApiResponse")) {
            snapshot.remove("json." + BASE + ".in.rest.dto." + name);
            baseline.remove("json." + BASE + ".in.rest.dto." + name);
        }
        assertThat(snapshot).as("JSON names, sample values, SQL table/columns and mapped values")
                .containsExactlyInAnyOrderEntriesOf(new TreeMap<>(baseline.entrySet().stream()
                        .collect(java.util.stream.Collectors.toMap(e -> e.getKey().toString(), e -> e.getValue().toString()))));
    }

    private void normalizeColumn(Map<String, Object> values, String current, String previous) {
        assertThat(values).containsKey(current).doesNotContainKey(previous);
        values.put(previous, values.remove(current));
    }

    private String digest(String value) throws Exception {
        return "sha256:" + HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256")
                .digest(value.getBytes(StandardCharsets.UTF_8)));
    }

    private Object fixture(Class<?> type) throws Exception {
        if (type == java.time.Instant.class) return java.time.Instant.parse("2026-01-01T00:00:00Z");
        if (type == java.math.BigDecimal.class) return java.math.BigDecimal.TEN;
        if (type == String.class) return "contract-fixture";
        if (type == UUID.class) return UUID.fromString("12345678-1234-4234-8234-123456789abc");
        if (type == boolean.class || type == Boolean.class) return true;
        if (type == int.class || type == Integer.class) return 7;
        if (type == long.class || type == Long.class) return 11L;
        if (type == double.class || type == Double.class) return 2.5;
        if (type == LocalDate.class) return LocalDate.of(2026, 10, 22);
        if (type == LocalDateTime.class) return LocalDateTime.of(2026, 10, 22, 12, 0);
        if (List.class.isAssignableFrom(type)) return List.of();
        if (Map.class.isAssignableFrom(type)) return Map.of("sample", "value");
        if (type == Object.class) return "contract-fixture";
        if (type.isArray()) return java.lang.reflect.Array.newInstance(type.getComponentType(), 0);
        if (type.isRecord()) {
            var components = type.getRecordComponents();
            Class<?>[] types = Arrays.stream(components).map(java.lang.reflect.RecordComponent::getType).toArray(Class<?>[]::new);
            Object[] arguments = new Object[types.length];
            for (int i = 0; i < types.length; i++) arguments[i] = fixture(types[i]);
            return type.getDeclaredConstructor(types).newInstance(arguments);
        }
        var constructor = type.getDeclaredConstructor();
        constructor.setAccessible(true);
        Object result = constructor.newInstance();
        for (var field : type.getDeclaredFields()) {
            if (Modifier.isStatic(field.getModifiers()) || field.isSynthetic()) continue;
            field.setAccessible(true);
            field.set(result, fixture(field.getType()));
        }
        return result;
    }
}
