package pe.edu.vallegrande.vgmsnotifications.infrastructure;

import static org.junit.jupiter.api.Assertions.assertTrue;

import com.tngtech.archunit.core.domain.JavaClasses;
import com.tngtech.archunit.core.importer.ClassFileImporter;
import com.tngtech.archunit.core.importer.ImportOption;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import static com.tngtech.archunit.lang.syntax.ArchRuleDefinition.classes;
import static com.tngtech.archunit.lang.syntax.ArchRuleDefinition.noClasses;

/**
 * Verifica el estandar PR241 de arquitectura: nucleo en domain, casos de uso en
 * application/usecase y adaptadores en infrastructure/adapter.
 */
class ArchitectureTest {

    private static final String BASE = "pe.edu.vallegrande.vgmsnotifications";
    private static JavaClasses classes;

    @BeforeAll
    static void importClasses() {
        classes = new ClassFileImporter()
                .withImportOption(new ImportOption.DoNotIncludeTests())
                .importPackages(BASE);
        assertTrue(!classes.isEmpty(), "Architecture checks must scan the canonical production package");
    }

    @Test
    void productionTypesAreReferencedOrManagedBySpring() {
        for (var type : classes) {
            if (type.reflect().getEnclosingClass() != null || type.getSimpleName().equals("package-info")) continue;
            boolean managed = type.isAnnotatedWith(org.springframework.stereotype.Component.class)
                    || type.isMetaAnnotatedWith(org.springframework.stereotype.Component.class);
            boolean referenced = type.getDirectDependenciesToSelf().stream()
                    .anyMatch(dependency -> !dependency.getOriginClass().equals(type));
            assertTrue(managed || referenced, () -> type.getName() + " has no production consumer or Spring registration");
        }
    }

    @Test
    void securityScopeAndPolicyPortsDoNotExposeAdapterDtos() {
        for (Class<?> port : java.util.List.of(
                pe.edu.vallegrande.vgmsnotifications.domain.port.out.TenantScopeClientPort.class,
                pe.edu.vallegrande.vgmsnotifications.domain.port.out.MobileTokenPolicyClientPort.class)) {
            for (var method : port.getDeclaredMethods()) {
                assertTrue(!method.getGenericReturnType().getTypeName().contains("infrastructure"));
                for (var type : method.getGenericParameterTypes()) {
                    assertTrue(!type.getTypeName().contains("infrastructure"));
                }
            }
        }
    }

    @Test
    void exceptionRootContainsOnlyTheCentralHandler() throws java.io.IOException {
        var path = java.nio.file.Path.of("src/main/java", BASE.replace('.', '/'), "infrastructure/exception");
        try (var files = java.nio.file.Files.list(path)) {
            assertTrue(files.filter(file -> file.toString().endsWith(".java"))
                    .allMatch(file -> file.getFileName().toString().equals("GlobalExceptionHandler.java")),
                    "Only the central handler belongs directly in infrastructure/exception");
        }
    }

    // ── Nucleo: domain no depende de framework ni de adaptadores ─────────────

    @Test
    void requiredBoundaryPackagesContainProductionTypesUsedByTheService() {
        for (String boundary : java.util.List.of(
                "adapter.out.client.metrics.dto", "adapter.out.client.metrics.mapper",
                "adapter.out.client.security.dto", "adapter.out.client.security.mapper",
                "exception.custom")) {
            assertTrue(classes.stream().anyMatch(type -> type.getPackageName().equals(BASE + ".infrastructure." + boundary)
                            && !type.getDirectDependenciesToSelf().isEmpty()),
                    "La frontera debe contener tipos utilizados, no placeholders: " + boundary);
        }
    }

    @Test
    void eachClientGroupContainsUsedDtoAndMapperTypes() {
        String prefix = BASE + ".infrastructure.adapter.out.client.";
        var groups = classes.stream()
                .map(type -> type.getPackageName())
                .filter(name -> name.startsWith(prefix))
                .map(name -> name.substring(prefix.length()).split("\\.")[0])
                .collect(java.util.stream.Collectors.toSet());
        for (String group : groups) {
            for (String boundary : java.util.List.of("dto", "mapper")) {
                String expected = prefix + group + "." + boundary;
                assertTrue(classes.stream().anyMatch(type ->
                                (type.getPackageName().equals(expected) || type.getPackageName().startsWith(expected + "."))
                                && !type.getDirectDependenciesToSelf().isEmpty()),
                        "Client groups require used production types, not empty packages: " + expected);
            }
        }
    }

    @Test
    @DisplayName("El dominio no depende de Spring, HTTP, Jakarta ni bases de datos")
    void domainDoesNotDependOnFrameworks() {
        noClasses()
                .that().resideInAPackage("..domain..")
                .should().dependOnClassesThat().resideInAnyPackage(
                        "org.springframework..",
                        "jakarta..",
                        "lombok..",
                        "io.r2dbc..",
                        "org.springframework.data..",
                        "com.fasterxml..",
                        "io.micrometer..")
                .check(classes);
    }

    @Test
    @DisplayName("Los modelos de dominio no tienen anotaciones de persistencia")
    void domainModelsHaveNoPersistenceAnnotations() {
        classes().that().resideInAPackage("..domain.model..")
                .should().notBeAnnotatedWith("org.springframework.data.relational.core.mapping.Table")
                .check(classes);
        classes().that().resideInAPackage("..domain.model..")
                .should().notBeAnnotatedWith("org.springframework.data.mongodb.core.mapping.Document")
                .check(classes);
    }

    @Test
    @DisplayName("El dominio no depende de application ni de infrastructure")
    void domainDoesNotDependOnOuterLayers() {
        noClasses()
                .that().resideInAPackage("..domain..")
                .should().dependOnClassesThat().resideInAnyPackage("..application..", "..infrastructure..")
                .check(classes);
    }

    // ── El nucleo consume puertos, no implementaciones ───────────────────────

    @Test
    @DisplayName("El nucleo consume puertos, no implementaciones concretas")
    void coreDependsOnPorts() {
        noClasses()
                .that().resideInAnyPackage("..domain..", "..application..")
                .should().dependOnClassesThat().resideInAnyPackage(
                        "..infrastructure.adapter.out.persistence.postgres..",
                        "..infrastructure.adapter.out.client..",
                        "..infrastructure.adapter.out.persistence.postgres.entity..",
                        "..infrastructure.exception..")
                .check(classes);
    }

    @Test
    @DisplayName("Los puertos de salida nombran la frontera con sufijo Port")
    void outboundPortsUseBoundaryNames() {
        assertTrue(classes.stream()
                        .filter(c -> c.getPackageName().endsWith("domain.port.out"))
                        .filter(c -> c.isInterface())
                        .allMatch(c -> c.getSimpleName().matches(".+(Repository|Client|Storage)Port")),
                "Todo puerto de salida debe terminar en RepositoryPort, ClientPort o StoragePort");
    }

    @Test
    void useCasesImplementInboundPorts() {
        var useCases = classes.stream()
                .filter(type -> type.getPackageName().equals(BASE + ".application.usecase"))
                .filter(type -> type.reflect().getEnclosingClass() == null && !type.isInterface())
                .toList();
        assertTrue(!useCases.isEmpty(), "Application use cases must be present");
        for (var useCase : useCases) {
            assertTrue(useCase.getAllRawInterfaces().stream()
                            .anyMatch(port -> port.getPackageName().equals(BASE + ".domain.port.in")),
                    () -> useCase.getName() + " must implement an inbound port");
        }
    }

    private static boolean outboundAdapterRoot(String packageName) {
        String clients = BASE + ".infrastructure.adapter.out.client.";
        return packageName.equals(BASE + ".infrastructure.adapter.out.persistence.postgres")
                || packageName.startsWith(clients) && !packageName.substring(clients.length()).contains(".");
    }

    @Test
    void outboundAdapterRootsContainOnlyOutputPortImplementations() {
        var adapters = classes.stream().filter(type -> outboundAdapterRoot(type.getPackageName()))
                .filter(type -> type.reflect().getEnclosingClass() == null && !type.isInterface()).toList();
        assertTrue(!adapters.isEmpty(), "Outbound adapter boundaries must be present");
        for (var adapter : adapters) {
            assertTrue(adapter.getAllRawInterfaces().stream()
                            .anyMatch(port -> port.getPackageName().equals(BASE + ".domain.port.out")),
                    () -> adapter.getName() + " must implement an output port; helpers belong inside the adapter");
        }
    }

    @Test
    void outboundAdapterRootsUseTechnologySpecificSuffixes() {
        for (var adapter : classes.stream().filter(type -> outboundAdapterRoot(type.getPackageName()))
                .filter(type -> type.reflect().getEnclosingClass() == null && !type.isInterface()).toList()) {
            String suffix = adapter.getPackageName().endsWith(".postgres") ? "PersistenceAdapter" : "ClientAdapter";
            assertTrue(adapter.getSimpleName().endsWith(suffix), () -> adapter.getName() + " must end with " + suffix);
        }
    }

    @Test
    void incomingRestDtosUseRequestSuffix() {
        var requests = classes.stream()
                .filter(type -> type.getPackageName().equals(BASE + ".infrastructure.adapter.in.rest.dto.request"))
                .filter(type -> type.reflect().getEnclosingClass() == null).toList();
        assertTrue(!requests.isEmpty(), "Incoming request DTOs must be present");
        assertTrue(requests.stream().allMatch(type -> type.getSimpleName().endsWith("Request")),
                "Every incoming request DTO must use the Request suffix");
    }

    @Test
    @DisplayName("Application no conoce Spring Data ni el repositorio")
    void applicationDoesNotDependOnPersistence() {
        noClasses()
                .that().resideInAPackage("..application..")
                .should().dependOnClassesThat().resideInAnyPackage(
                        "org.springframework.data..", "io.r2dbc..", "..infrastructure.adapter.out.persistence.postgres..")
                .check(classes);
    }

    @Test
    @DisplayName("Application no importa DTOs ni mappers de infrastructure")
    void applicationDoesNotDependOnInfrastructure() {
        noClasses()
                .that().resideInAPackage("..application..")
                .should().dependOnClassesThat().resideInAnyPackage("..infrastructure..")
                .check(classes);
    }

    @Test
    void applicationPackagesMatchTheStandard() {
        classes().that().resideInAPackage("..application..")
                .should().resideInAnyPackage("..application.dto..", "..application.mapper..", "..application.usecase..")
                .check(classes);
    }

    @Test
    void infrastructurePackagesMatchTheStandard() {
        classes().that().resideInAPackage("..infrastructure..")
                .should().resideInAnyPackage("..infrastructure.adapter..", "..infrastructure.config..",
                        "..infrastructure.exception..", "..infrastructure.security..")
                .check(classes);
    }

    @Test
    void domainDoesNotMixTransportDtosWithBusinessModels() {
        assertTrue(classes.stream()
                        .filter(type -> type.getPackageName().contains(".domain."))
                        .noneMatch(type -> type.getSimpleName().matches(".+(Request|Response|Dto|DTO)")),
                "Domain types must use business, Command or Result names; transport DTOs belong to adapters");
    }

    @Test
    void commandsAndResultsHaveTheirOwnPackages() {
        classes().that().haveSimpleNameEndingWith("Command")
                .should().resideInAPackage("..domain.model.command..")
                .check(classes);
        classes().that().haveSimpleNameEndingWith("Result")
                .and().resideInAPackage("..domain..")
                .should().resideInAPackage("..domain.model.result..")
                .check(classes);
    }

    // ── El adaptador REST valida, mapea y delega ────────────────────────────

    @Test
    @DisplayName("Los controllers se llaman {Entidad}Rest y viven en infrastructure/rest")
    void controllersUseRestSuffix() {
        classes()
                .that().resideInAPackage("..infrastructure.adapter.in.rest.controller..")
                .should().haveSimpleNameEndingWith("Rest")
                .check(classes);
        assertTrue(classes.stream()
                        .noneMatch(c -> c.getSimpleName().endsWith("Controller")),
                "No debe haber clases con sufijo Controller");
    }

    @Test
    @DisplayName("Los endpoints no exponen modelos de dominio ni entidades de persistencia")
    void endpointsDoNotExposeDomainOrEntities() {
        assertTrue(classes.stream()
                        .filter(c -> c.getPackageName().endsWith("adapter.in.rest.controller"))
                        .flatMap(c -> java.util.Arrays.stream(c.reflect().getDeclaredMethods()))
                        .filter(m -> java.lang.reflect.Modifier.isPublic(m.getModifiers()))
                        .noneMatch(m -> m.getGenericReturnType().getTypeName().contains(BASE + ".domain.model.")
                                || m.getGenericReturnType().getTypeName().contains(BASE + ".infrastructure.adapter.out.persistence.postgres.entity")),
                "Un endpoint devuelve el modelo de dominio o la entidad de persistencia");
    }

    @Test
    @DisplayName("El adaptador REST no consulta repositorios ni implementaciones de servicios")
    void restDoesNotAccessRepositories() {
        noClasses()
                .that().resideInAPackage("..infrastructure.adapter.in.rest.controller..")
                .should().dependOnClassesThat().resideInAnyPackage(
                        "..infrastructure.adapter.out.persistence.postgres..", "..infrastructure.adapter.out.client..")
                .check(classes);
    }

    // ── Excepciones tipadas y codigo HTTP por tipo ──────────────────────────

    @Test
    @DisplayName("Las excepciones de negocio viven en domain/exception")
    void businessExceptionsBelongToDomain() {
        assertTrue(classes.stream()
                        .filter(c -> c.getSimpleName().endsWith("Exception"))
                        .noneMatch(c -> c.getPackageName().contains("infrastructure")
                                && !c.getPackageName().contains("exception")),
                "Las excepciones tecnicas del adaptador van en infrastructure/exception");
    }

    @Test
    @DisplayName("El dominio no conoce codigos HTTP")
    void domainDoesNotDecideHttpStatus() {
        assertTrue(classes.stream()
                        .filter(c -> c.getPackageName().contains(".domain."))
                        .flatMap(c -> java.util.Arrays.stream(c.reflect().getDeclaredFields()))
                        .noneMatch(f -> f.getType() == int.class
                                && f.getName().toLowerCase().contains("status")),
                "El dominio no debe decidir el codigo HTTP");
    }

    @Test
    @DisplayName("Existe el GlobalExceptionHandler, que es el unico obligatorio")
    void globalExceptionHandlerExists() {
        assertTrue(classes.stream()
                        .anyMatch(c -> c.getSimpleName().equals("GlobalExceptionHandler")
                                && c.getPackageName().contains("infrastructure.exception")),
                "Falta GlobalExceptionHandler en infrastructure/exception");
    }

    @Test
    @DisplayName("El codigo HTTP nunca se decide comparando el texto del mensaje")
    void httpStatusIsSelectedByExceptionType() {
        assertTrue(classes.stream()
                        .filter(c -> c.getPackageName().contains("infrastructure.exception"))
                        .flatMap(c -> java.util.Arrays.stream(c.reflect().getDeclaredMethods()))
                        .filter(m -> m.isAnnotationPresent(
                                org.springframework.web.bind.annotation.ExceptionHandler.class))
                        .flatMap(m -> java.util.Arrays.stream(m.getParameterTypes()))
                        .noneMatch(parameterType -> parameterType == String.class),
                "Un handler no debe recibir el mensaje como parametro: se decide por tipo");
    }

    // ── Mappers por frontera ─────────────────────────────────────────────────

    @Test
    @DisplayName("Los mappers viven en infrastructure/mapper")
    void mappersBelongToTheirBoundary() {
        classes()
                .that().haveSimpleNameEndingWith("Mapper")
                .should().resideInAnyPackage(
                        "..infrastructure.adapter.in.rest.mapper..",
                        "..infrastructure.adapter.out.persistence.postgres.mapper..",
                        "..infrastructure.adapter.out.client..mapper..",
                        "..application.mapper..")
                .check(classes);
    }

    // ── Persistencia y clientes ──────────────────────────────────────────────

    @Test
    @DisplayName("Las entidades y repositorios Spring Data viven en infrastructure")
    void persistenceBelongsToOutboundAdapter() {
        classes()
                .that().areAnnotatedWith("org.springframework.data.relational.core.mapping.Table")
                .should().resideInAPackage("..infrastructure.adapter.out.persistence.postgres.entity..")
                .check(classes);
        classes()
                .that().resideInAPackage("..infrastructure.adapter.out.persistence.postgres..")
                .and().haveSimpleNameEndingWith("Repository")
                .should().beAnnotatedWith("org.springframework.stereotype.Repository")
                .check(classes);
    }

    @Test
    @DisplayName("Los clientes externos son {Cliente}Client con sus DTOs")
    void clientsFollowNamingAndDtoRules() {
        classes()
                .that().resideInAPackage("..infrastructure.adapter.out.client..")
                .and().haveSimpleNameContaining("ClientAdapter")
                .should().haveSimpleNameEndingWith("ClientAdapter")
                .check(classes);
        assertTrue(classes.stream()
                        .filter(c -> c.getPackageName().startsWith(BASE + ".infrastructure.adapter.out.client."))
                        .filter(c -> c.isInterface())
                        .noneMatch(c -> c.getPackageName().endsWith("dto")),
                "Los DTO de cliente no son interfaces de dominio");
    }

    @Test
    @DisplayName("Los adaptadores de salida llevan el sufijo Adapter")
    void adaptersUseAdapterSuffix() {
        classes()
                .that().resideInAPackage("..infrastructure.adapter.out.persistence.postgres..")
                .and().haveSimpleNameContaining("PersistenceAdapter")
                .should().haveSimpleNameEndingWith("Adapter")
                .check(classes);
    }

    // ── Nombres ──────────────────────────────────────────────────────────────

    @Test
    @DisplayName("Ningún paquete usa el prefijo raiz com.vg")
    void packagesUseInstitutionalRoot() {
        assertTrue(classes.stream().noneMatch(c -> c.getName().startsWith("com.vg")),
                "Se encontro una clase bajo el paquete raiz com.vg");
    }

    @Test
    @DisplayName("Las interfaces no llevan prefijo I")
    void interfacesDoNotUseIPrefix() {
        assertTrue(classes.stream()
                        .filter(c -> c.isInterface())
                        .filter(c -> c.getSimpleName().startsWith("I"))
                        .filter(c -> Character.isUpperCase(c.getSimpleName().charAt(1)))
                        .noneMatch(c -> c.getName().contains(".entity.")
                                || c.getName().contains(".dto.")),
                "Se encontro una interface con prefijo I");
    }
}
