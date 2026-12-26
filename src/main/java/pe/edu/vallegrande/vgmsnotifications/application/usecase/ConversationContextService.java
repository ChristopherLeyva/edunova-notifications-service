package pe.edu.vallegrande.vgmsnotifications.application.usecase;

import pe.edu.vallegrande.vgmsnotifications.domain.model.UserRole;
import java.util.*;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.Function;
import java.util.stream.Collectors;
import org.springframework.stereotype.Service;
import pe.edu.vallegrande.vgmsnotifications.domain.model.BusinessErrors;
import pe.edu.vallegrande.vgmsnotifications.domain.model.Conversation;
import pe.edu.vallegrande.vgmsnotifications.domain.model.ConversationAccessPolicy;
import pe.edu.vallegrande.vgmsnotifications.domain.model.result.ConversationContextResult;
import pe.edu.vallegrande.vgmsnotifications.domain.port.in.GetConversationContextUseCase;
import pe.edu.vallegrande.vgmsnotifications.domain.port.in.EnrichConversationAcademicContextUseCase;
import pe.edu.vallegrande.vgmsnotifications.domain.port.out.*;
import pe.edu.vallegrande.vgmsnotifications.domain.vo.*;
import reactor.core.publisher.Flux;
import reactor.core.publisher.Mono;

@Service
public class ConversationContextService implements GetConversationContextUseCase {
    /** Consultas de hijos en paralelo por apoderado. */
    private static final int CHILD_LOOKUP_CONCURRENCY = 4;
    private final UserClientPort users;
    private final InstitutionClientPort institutions;
    private final ConversationRepositoryPort conversations;
    private final CallerClientPort caller;
    private final TenantScopeClientPort scope;
    private final BusinessErrors failures;
    private final EnrichConversationAcademicContextUseCase academics;

    public ConversationContextService(UserClientPort users, InstitutionClientPort institutions,
            ConversationRepositoryPort conversations, CallerClientPort caller,
            TenantScopeClientPort scope, BusinessErrors failures, EnrichConversationAcademicContextUseCase academics) {
        this.users = users; this.institutions = institutions; this.conversations = conversations;
        this.caller = caller; this.scope = scope; this.failures = failures;
        this.academics = academics;
    }

    @Override
    public Mono<InstitutionProfile> getCurrentInstitution() {
        return caller.requireAuthenticated().then(scope.requireTenantId()).flatMap(institutions::getInstitution);
    }

    @Override
    public Mono<ConversationContextResult> getCurrentProfile() {
        return caller.requireAuthenticated().flatMap(actor -> scope.requireTenantId().flatMap(tenant -> {
            Map<UUID, Mono<ConversationContact>> cache = new ConcurrentHashMap<>();
            return contact(actor.userId(), cache)
                    .filter(person -> person.active() && tenant.equals(person.tenantId()))
                    .switchIfEmpty(Mono.error(failures.forbidden("El perfil no pertenece a la institución")))
                    .flatMap(person -> {
                        Mono<List<ConversationChild>> children = UserRole.PARENT.matches(person.role())
                                ? users.getConversationChildren(person.id()).flatMapMany(Flux::fromIterable)
                                        .filter(link -> link.approved() && person.id().equals(link.parentId()) && link.studentId() != null)
                                        .distinct(ConversationFamilyLink::studentId)
                                        .concatMap(link -> contact(link.studentId(), cache)
                                                .filter(child -> child.active() && tenant.equals(child.tenantId()) && UserRole.STUDENT.matches(child.role()))
                                                .map(child -> new ConversationChild(child.id(), child.fullName(), child.gender(),
                                                        link.kinshipType(), link.primary())))
                                        .collectList()
                                : Mono.just(List.of());
                        return Mono.zip(institutions.getInstitution(tenant), children,
                                (institution, family) -> new ConversationContextResult(null, institution,
                                        List.of(participant(person, family))));
                    });
        }));
    }

    @Override
    public Mono<ConversationContextResult> getDirectory(String query, int limit) {
        if (limit < 1 || limit > ConversationAccessPolicy.MAX_DIRECTORY_RESULTS || (query != null && (query.length() > ConversationAccessPolicy.MAX_DIRECTORY_QUERY_LENGTH || query.codePoints().anyMatch(Character::isISOControl)))) {
            return Mono.error(failures.invalid("Consulta de participantes fuera del rango permitido"));
        }
        return caller.requireAuthenticated().flatMap(actor -> {
            if (!ConversationAccessPolicy.canBrowseFamilies(actor.role())) {
                return Mono.error(failures.forbidden("El directorio de apoderados requiere personal autorizado"));
            }
            return scope.requireTenantId().flatMap(tenant -> Mono.zip(
                    institutions.getInstitution(tenant), users.getConversationDirectoryUsers(),
                    users.getConversationDirectoryLinks()).flatMap(data -> {
                if (!data.getT1().active()) return Mono.error(failures.conflict("La institución no está activa"));
                Map<UUID, ConversationContact> contacts = data.getT2().stream()
                        .filter(person -> person.id() != null && tenant.equals(person.tenantId()))
                        .collect(Collectors.toMap(ConversationContact::id, Function.identity(), (first, second) -> first));
                String search = normalize(query);
                List<ConversationParticipant> parents = contacts.values().stream()
                        .filter(person -> person.active() && UserRole.PARENT.matches(person.role()))
                        .map(parent -> participant(parent, directoryChildren(parent.id(), contacts, data.getT3())))
                        .filter(parent -> search.isEmpty() || normalize(parent.fullName()).contains(search)
                                || parent.children().stream().anyMatch(child -> normalize(child.fullName()).contains(search)))
                        .sorted(Comparator.comparing(ConversationParticipant::fullName).thenComparing(value -> value.id().toString()))
                        .limit(limit).toList();
                return Mono.just(new ConversationContextResult(null, data.getT1(), parents));
            }));
        }).flatMap(academics::enrich);
    }

    private List<ConversationChild> directoryChildren(UUID parent, Map<UUID, ConversationContact> contacts,
            List<ConversationFamilyLink> links) {
        Map<UUID, ConversationChild> children = new LinkedHashMap<>();
        links.stream().filter(link -> link.approved() && parent.equals(link.parentId()))
                .sorted(Comparator.comparing(ConversationFamilyLink::primary).reversed())
                .forEach(link -> {
                    ConversationContact child = contacts.get(link.studentId());
                    if (child != null && child.active() && UserRole.STUDENT.matches(child.role())) {
                        children.putIfAbsent(child.id(), new ConversationChild(child.id(), child.fullName(), child.gender(), link.kinshipType(), link.primary()));
                    }
                });
        return List.copyOf(children.values());
    }

    @Override
    public Mono<ConversationContextResult> getContext(UUID id) {
        if (id == null || id.equals(new UUID(0, 0))) {
            return Mono.error(failures.invalid("Indique una conversación válida"));
        }
        return caller.requireAuthenticated()
                .flatMap(actor -> visibleConversation(actor, id).flatMap(conversation -> buildContext(actor, conversation)))
                .flatMap(academics::enrich);
    }

    /** Solo un participante la ve; si está eliminada, además debe poder gestionarla. */
    private Mono<Conversation> visibleConversation(CallerClientPort.Caller actor, UUID id) {
        return scope.requireTenantId().flatMap(tenant -> conversations.findByTenantIdAndId(tenant, id))
                .filter(conversation -> ConversationAccessPolicy.canParticipate(actor.userId(), actor.tenantId(), conversation))
                .switchIfEmpty(Mono.error(failures.forbidden("No participas en esta conversación")))
                .flatMap(conversation -> {
                    boolean deleted = conversation.getDeletedAt() != null || Boolean.FALSE.equals(conversation.getIsActive());
                    return deleted && !ConversationAccessPolicy.canManage(actor.userId(), actor.role(), conversation)
                            ? Mono.error(failures.forbidden("No puedes gestionar esta conversación eliminada"))
                            : Mono.just(conversation);
                });
    }

    private Mono<ConversationContextResult> buildContext(CallerClientPort.Caller actor, Conversation conversation) {
        boolean staff = ConversationAccessPolicy.canBrowseFamilies(actor.role());
        Mono<List<ConversationContact>> directory = staff ? users.getConversationDirectoryUsers() : Mono.just(List.of());
        Mono<List<ConversationFamilyLink>> links = staff ? users.getConversationDirectoryLinks()
                : UserRole.PARENT.matches(actor.role()) ? users.getConversationChildren(actor.userId()) : Mono.just(List.of());
        return Mono.zip(institutions.getInstitution(conversation.getTenantId()), directory, links).flatMap(data -> {
            var view = new ContextView(actor, conversation, staff, data.getT3(), preloadedContacts(conversation, data.getT2()));
            return Flux.fromIterable(conversation.getParticipants())
                    .concatMap(member -> participantOf(member, view))
                    .collectList()
                    .map(participants -> new ConversationContextResult(conversation.getId(), data.getT1(), participants));
        });
    }

    /** Los contactos del directorio de la misma sede se reutilizan sin volver a consultarlos. */
    private static Map<UUID, Mono<ConversationContact>> preloadedContacts(Conversation conversation, List<ConversationContact> directory) {
        Map<UUID, Mono<ConversationContact>> cache = new ConcurrentHashMap<>();
        directory.stream()
                .filter(person -> person.id() != null && conversation.getTenantId().equals(person.tenantId()))
                .forEach(person -> cache.put(person.id(), Mono.just(person)));
        return cache;
    }

    private Mono<ConversationParticipant> participantOf(UUID member, ContextView view) {
        UUID tenant = view.conversation().getTenantId();
        return contact(member, view.cache())
                .filter(person -> tenant.equals(person.tenantId()) || UserRole.ADMIN.matches(person.role()))
                .switchIfEmpty(Mono.error(failures.forbidden("Participante ajeno a la institución")))
                .flatMap(person -> showsChildren(person, view)
                        ? childrenOf(person, view).map(children -> participant(person, children))
                        : Mono.just(participant(person, List.of())));
    }

    /** El personal ve los hijos de cada apoderado; un apoderado, solo los suyos. */
    private static boolean showsChildren(ConversationContact person, ContextView view) {
        return UserRole.PARENT.matches(person.role()) && (view.staff() || view.actor().userId().equals(person.id()));
    }

    private Mono<List<ConversationChild>> childrenOf(ConversationContact parent, ContextView view) {
        UUID tenant = view.conversation().getTenantId();
        return Flux.fromIterable(view.links())
                .filter(link -> link.approved() && parent.id().equals(link.parentId()) && link.studentId() != null)
                .distinct(ConversationFamilyLink::studentId)
                .flatMap(link -> contact(link.studentId(), view.cache())
                        .filter(child -> child.active() && tenant.equals(child.tenantId()) && UserRole.STUDENT.matches(child.role()))
                        .map(child -> new ConversationChild(child.id(), child.fullName(), child.gender(),
                                link.kinshipType(), link.primary())), CHILD_LOOKUP_CONCURRENCY)
                .collectList();
    }

    private record ContextView(CallerClientPort.Caller actor, Conversation conversation, boolean staff,
                               List<ConversationFamilyLink> links, Map<UUID, Mono<ConversationContact>> cache) { }

    private Mono<ConversationContact> contact(UUID id, Map<UUID, Mono<ConversationContact>> cache) {
        return cache.computeIfAbsent(id, key -> users.getConversationContact(key)
                .filter(person -> key.equals(person.id()))
                .switchIfEmpty(Mono.error(failures.notFound("Participante no disponible"))).cache());
    }

    private ConversationParticipant participant(ConversationContact person, List<ConversationChild> children) {
        return new ConversationParticipant(person.id(), person.firstName(), person.lastName(), person.fullName(),
                person.role(), person.gender(), person.active(), List.copyOf(children));
    }

    private String normalize(String value) {
        return java.text.Normalizer.normalize(value == null ? "" : value.trim(), java.text.Normalizer.Form.NFD)
                .replaceAll("\\p{M}", "").toLowerCase(Locale.ROOT);
    }
}
