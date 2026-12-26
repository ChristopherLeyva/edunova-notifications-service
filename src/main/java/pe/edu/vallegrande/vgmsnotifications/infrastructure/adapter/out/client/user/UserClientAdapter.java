package pe.edu.vallegrande.vgmsnotifications.infrastructure.adapter.out.client.user;

import pe.edu.vallegrande.vgmsnotifications.domain.port.out.UserClientPort;
import pe.edu.vallegrande.vgmsnotifications.domain.vo.UserProfile;
import pe.edu.vallegrande.vgmsnotifications.domain.vo.ConversationContact;
import pe.edu.vallegrande.vgmsnotifications.domain.vo.ConversationFamilyLink;
import pe.edu.vallegrande.vgmsnotifications.infrastructure.adapter.out.client.user.dto.ConversationContactResponse;
import pe.edu.vallegrande.vgmsnotifications.infrastructure.adapter.out.client.user.dto.ConversationFamilyLinkResponse;
import pe.edu.vallegrande.vgmsnotifications.infrastructure.adapter.out.client.user.mapper.ConversationContactMapper;
import pe.edu.vallegrande.vgmsnotifications.infrastructure.adapter.out.client.user.dto.UserResponse;
import pe.edu.vallegrande.vgmsnotifications.infrastructure.adapter.out.client.user.dto.UserApiResponse;
import org.springframework.core.ParameterizedTypeReference;
import pe.edu.vallegrande.vgmsnotifications.infrastructure.adapter.out.client.user.dto.VerifyParentRequest;
import pe.edu.vallegrande.vgmsnotifications.infrastructure.adapter.out.client.user.mapper.UserMapper;
import pe.edu.vallegrande.vgmsnotifications.domain.exception.AccessRequestException;
import org.springframework.http.HttpStatus;
import io.github.resilience4j.circuitbreaker.annotation.CircuitBreaker;
import io.github.resilience4j.retry.annotation.Retry;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;
import org.springframework.web.reactive.function.client.WebClient;
import reactor.core.publisher.Mono;
import reactor.core.publisher.Flux;

import java.util.List;
import java.util.Set;
import java.util.UUID;
import pe.edu.vallegrande.vgmsnotifications.infrastructure.config.DependencyClientConfig;

@Component
public class UserClientAdapter implements UserClientPort {

    private static final java.time.Duration TIMEOUT = java.time.Duration.ofSeconds(10);
    /** Directivos que se consultan por rol para avisos de gestión. */
    private static final int STAFF_DIRECTORY_LIMIT = 25;
    private static final Logger log = LoggerFactory.getLogger(UserClientAdapter.class);
    private static final String USER_API = "/api/v1/users";
    private static final ParameterizedTypeReference<UserApiResponse<UserResponse>> USER = new ParameterizedTypeReference<>() { };
    private static final ParameterizedTypeReference<UserApiResponse<List<UserResponse>>> USERS = new ParameterizedTypeReference<>() { };
    private static final ParameterizedTypeReference<UserApiResponse<ConversationContactResponse>> CONTACT = new ParameterizedTypeReference<>() { };
    private static final ParameterizedTypeReference<UserApiResponse<List<ConversationContactResponse>>> CONTACTS = new ParameterizedTypeReference<>() { };
    private static final ParameterizedTypeReference<UserApiResponse<List<ConversationFamilyLinkResponse>>> LINKS = new ParameterizedTypeReference<>() { };
    private final WebClient webClient;
    private final WebClient authorizationClient;
    private final WebClient verificationClient;
    private final WebClient bootstrapClient;

    private static <T> Mono<T> data(UserApiResponse<T> response) {
        if (response == null || !response.success() || response.data() == null) {
            return Mono.error(new pe.edu.vallegrande.vgmsnotifications.domain.exception.DependencyFailureException(
                    "El servicio de usuarios devolvió una respuesta inválida"));
        }
        return Mono.just(response.data());
    }

    public UserClientAdapter(WebClient.Builder builder,
            @Value("${services.user-url:http://vg-ms-user:5082}") String userUrl,
            pe.edu.vallegrande.vgmsnotifications.domain.port.out.ServiceIdentityClientPort identities) {
        this.webClient = DependencyClientConfig.translateErrors(builder.clone()).baseUrl(userUrl)
                .filter(DependencyClientConfig.relayUserToken())
                .filter(DependencyClientConfig.serviceCredential(identities, "user", false)).build();
        this.authorizationClient = this.webClient;
        this.bootstrapClient = DependencyClientConfig.translateErrors(builder.clone()).baseUrl(userUrl)
                .filter(DependencyClientConfig.serviceCredential(identities, "parent-bootstrap", true)).build();
        this.verificationClient = this.bootstrapClient;
    }

    @Override
    @CircuitBreaker(name = "user-service", fallbackMethod = "failList")
    @Retry(name = "user-service")
    public Mono<List<UUID>> getStudentGuardians(UUID studentId) {
        return webClient.get()
                .uri(USER_API + "/students/{id}/guardians", studentId)
                .retrieve()
                .bodyToMono(USERS).transform(DependencyClientConfig::requireResponse).flatMap(UserClientAdapter::data).flatMapMany(Flux::fromIterable)
                .<UUID>handle((m, sink) -> {
                    UUID id = UserMapper.parseId(UserMapper.firstPresent(m.parentId(), m.id()));
                    if (id != null) sink.next(id);
                })
                .collectList().onErrorMap(DependencyClientConfig::translate);
    }

    @Override
    @CircuitBreaker(name = "user-service", fallbackMethod = "failList")
    @Retry(name = "user-service")
    public Mono<List<UUID>> getAllParents() {
        return webClient.get()
                .uri(USER_API + "/parents")
                .retrieve()
                .bodyToMono(USERS).transform(DependencyClientConfig::requireResponse).flatMap(UserClientAdapter::data).flatMapMany(Flux::fromIterable)
                .<UUID>handle((m, sink) -> {
                    // vg-ms-user devuelve el id en el campo "id" (algunas
                    // versiones usaban "userId"): soportar ambos.
                    UUID id = UserMapper.parseId(UserMapper.firstPresent(m.userId(), m.id()));
                    if (id != null) sink.next(id);
                })
                .collectList().onErrorMap(DependencyClientConfig::translate);
    }

    @Override
    @CircuitBreaker(name = "user-service", fallbackMethod = "failList")
    @Retry(name = "user-service")
    public Mono<List<UUID>> getManagementStaff() {
        Set<String> managementRoles = Set.of("SECRETARY", "SECRETARIA", "COORDINATOR", "COORDINADOR", "DIRECTOR");
        return Flux.fromIterable(List.of("DIRECTOR", "COORDINATOR", "SECRETARY"))
                .concatMap(role -> webClient.get()
                .uri(builder -> builder.path(USER_API + "/directory").queryParam("role", role)
                        .queryParam("limit", STAFF_DIRECTORY_LIMIT).build())
                .retrieve()
                .bodyToMono(USERS).transform(DependencyClientConfig::requireResponse).flatMap(UserClientAdapter::data).flatMapMany(Flux::fromIterable))
                .filter(m -> {
                    String role = UserMapper.firstPresent(m.roleCode(), m.role());
                    return role != null && managementRoles.contains(role);
                })
                .handle((UserResponse m, reactor.core.publisher.SynchronousSink<UUID> sink) -> {
                    UUID id = UserMapper.parseId(UserMapper.firstPresent(m.id(), m.userId()));
                    if (id != null) sink.next(id);
                })
                .distinct()
                .collectList().onErrorMap(DependencyClientConfig::translate);
    }

    @Override
    @CircuitBreaker(name = "user-service", fallbackMethod = "failProfile")
    @Retry(name = "user-service")
    public Mono<UserProfile> getUser(UUID userId) {
        return webClient.get()
                .uri(USER_API + "/{id}", userId)
                .retrieve()
                .bodyToMono(USER).transform(DependencyClientConfig::requireResponse).flatMap(UserClientAdapter::data)
                .map(UserMapper::toDomain).onErrorMap(DependencyClientConfig::translate);
    }

    @Override
    public Mono<UserProfile> getUserForAuthorization(UUID userId) {
        return useBootstrap().flatMap(bootstrap -> bootstrap
                        ? bootstrapParent(userId).map(UserMapper::toDomain) : ordinaryAuthorizationProfile(userId))
                .timeout(TIMEOUT).onErrorMap(DependencyClientConfig::translate);
    }

    private Mono<UserProfile> ordinaryAuthorizationProfile(UUID userId) {
        return authorizationClient.get().uri(USER_API + "/{id}", userId).retrieve().bodyToMono(USER)
                .transform(DependencyClientConfig::requireResponse).flatMap(UserClientAdapter::data)
                .flatMap(response -> userId.equals(UserMapper.parseId(UserMapper.firstPresent(response.userId(), response.id())))
                        ? Mono.just(UserMapper.toDomain(response))
                        : Mono.error(new pe.edu.vallegrande.vgmsnotifications.domain.exception.DependencyFailureException(
                                "La identidad devuelta no coincide con el usuario solicitado")));
    }

    @Override
    @CircuitBreaker(name = "user-service", fallbackMethod = "failList")
    @Retry(name = "user-service")
    public Mono<List<UUID>> getParentChildren(UUID parentId) {
        return webClient.get()
                .uri(USER_API + "/parents/{parentId}/children", parentId)
                .retrieve()
                .bodyToMono(USERS).transform(DependencyClientConfig::requireResponse).flatMap(UserClientAdapter::data).flatMapMany(Flux::fromIterable)
                .<UUID>handle((m, sink) -> {
                    UUID id = UserMapper.parseId(m.studentId());
                    if (id != null) sink.next(id);
                })
                .collectList().onErrorMap(DependencyClientConfig::translate);
    }

    @Override
    @CircuitBreaker(name = "user-service", fallbackMethod = "failParentVerification")
    @Retry(name = "user-service")
    public Mono<UserProfile> verifyParent(String nationalId, String phone) {
        return verificationClient.post()
                .uri(USER_API + "/auth/mobile/verify-parent")
                .bodyValue(new VerifyParentRequest(nationalId, phone))
                .retrieve()
                .onStatus(status -> status.is4xxClientError() && status.value() == HttpStatus.NOT_FOUND.value(),
                        response -> response.releaseBody()
                                .thenReturn(new AccessRequestException("No registrado como apoderado")))
                .bodyToMono(USER).transform(DependencyClientConfig::requireResponse).flatMap(UserClientAdapter::data)
                .flatMap(verified -> {
                    UUID id = UserMapper.parseId(UserMapper.firstPresent(verified.userId(), verified.id()));
                    if (id == null || !"PARENT".equals(verified.roleCode()) || !Boolean.TRUE.equals(verified.active())
                            || UserMapper.parseId(verified.tenantId()) == null) {
                        return Mono.error(new pe.edu.vallegrande.vgmsnotifications.domain.exception.DependencyFailureException(
                                "El servicio remoto no confirmó el perfil del apoderado"));
                    }
                    return Mono.just(UserMapper.toDomain(verified));
                })
                .onErrorMap(DependencyClientConfig::translate);
    }

    @SuppressWarnings("unused")
    private Mono<List<UUID>> failList(Throwable t) {
        log.warn("User list request failed errorType={}", t.getClass().getSimpleName());
        return Mono.error(DependencyClientConfig.translate(t));
    }

    private Mono<Boolean> useBootstrap() {
        return Mono.zip(DependencyClientConfig.hasWebSession(),
                pe.edu.vallegrande.vgmsnotifications.infrastructure.security.RequestTenant.getCurrentTenantId())
                .map(context -> !context.getT1() && context.getT2().isEmpty());
    }

    private Mono<UserResponse> bootstrapParent(UUID id) {
        return bootstrapClient.get().uri(USER_API + "/parents/{id}/authorization-context", id).retrieve().bodyToMono(USER)
                .transform(DependencyClientConfig::requireResponse).flatMap(UserClientAdapter::data)
                .filter(value -> id.equals(UserMapper.parseId(UserMapper.firstPresent(value.userId(), value.id())))
                        && "PARENT".equals(value.roleCode()) && Boolean.TRUE.equals(value.active())
                        && UserMapper.parseId(value.tenantId()) != null)
                .switchIfEmpty(Mono.error(new pe.edu.vallegrande.vgmsnotifications.domain.exception.DependencyFailureException(
                        "El servicio remoto no confirmó el apoderado solicitado")));
    }

    @Override
    public Mono<ConversationContact> getConversationContact(UUID id) {
        return useBootstrap().flatMap(bootstrap -> bootstrap
                ? bootstrapParent(id).map(value -> new ConversationContact(id, value.firstName(), value.lastName(),
                        "PARENT", null, UserMapper.parseId(value.tenantId()), Boolean.TRUE.equals(value.active())))
                : authorizationClient.get().uri(USER_API + "/{id}", id).retrieve().bodyToMono(CONTACT)
                    .transform(DependencyClientConfig::requireResponse).flatMap(UserClientAdapter::data)
                    .map(ConversationContactMapper::toContact))
                .timeout(TIMEOUT).onErrorMap(DependencyClientConfig::translate);
    }

    @Override
    public Mono<List<ConversationContact>> getConversationDirectoryUsers() {
        return webClient.get().uri(USER_API).retrieve().bodyToMono(CONTACTS)
                .transform(DependencyClientConfig::requireResponse).flatMap(UserClientAdapter::data)
                .map(items -> items.stream().map(ConversationContactMapper::toContact).toList())
                .timeout(TIMEOUT).onErrorMap(DependencyClientConfig::translate);
    }

    @Override
    public Mono<List<ConversationFamilyLink>> getConversationDirectoryLinks() {
        return conversationLinks(USER_API + "/parent-student-links");
    }

    @Override
    public Mono<List<ConversationFamilyLink>> getConversationChildren(UUID parentId) {
        return conversationLinks(USER_API + "/parents/" + parentId + "/children");
    }

    private Mono<List<ConversationFamilyLink>> conversationLinks(String path) {
        return webClient.get().uri(path).retrieve().bodyToMono(LINKS)
                .transform(DependencyClientConfig::requireResponse).flatMap(UserClientAdapter::data)
                .map(items -> items.stream().map(ConversationContactMapper::toLink).toList())
                .timeout(TIMEOUT).onErrorMap(DependencyClientConfig::translate);
    }

    @SuppressWarnings("unused")
    private Mono<UserProfile> failProfile(UUID userId, Throwable t) {
        log.warn("User profile request failed errorType={}", t.getClass().getSimpleName());
        return Mono.error(DependencyClientConfig.translate(t));
    }

    /** La verificación de login no puede degradar a "vacío": falla explícita. */
    @SuppressWarnings("unused")
    private Mono<UserProfile> failParentVerification(String nationalId, String phone, Throwable t) {
        if (t instanceof AccessRequestException) {
            return Mono.error(t);
        }
        Throwable cause = t.getCause() != null ? t.getCause() : t;
        if (cause instanceof AccessRequestException) {
            return Mono.error(cause);
        }
        log.warn("Parent verification failed errorType={}", t.getClass().getSimpleName());
        return Mono.error(DependencyClientConfig.translate(t));
    }
}
