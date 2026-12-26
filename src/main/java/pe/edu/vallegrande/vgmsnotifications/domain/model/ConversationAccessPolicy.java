package pe.edu.vallegrande.vgmsnotifications.domain.model;

import java.util.UUID;

/** Shared rules for lifecycle and institutional context; no framework types. */
public final class ConversationAccessPolicy {
    /** Tamaño máximo (y por defecto) de una página del directorio de participantes. */
    public static final int MAX_DIRECTORY_RESULTS = 50;
    public static final int MAX_DIRECTORY_QUERY_LENGTH = 100;
    private static final java.util.Set<UserRole> DIRECTORY_ROLES = java.util.Set.of(
            UserRole.ADMIN, UserRole.DIRECTOR, UserRole.COORDINATOR, UserRole.SECRETARY,
            UserRole.TEACHER, UserRole.AUXILIARY, UserRole.DEVELOPER);

    private ConversationAccessPolicy() { }
    public static boolean canParticipate(UUID userId, String tenantId, Conversation conversation) {
        return userId != null && tenantId != null && conversation.getParticipants() != null
                && conversation.getParticipants().contains(userId)
                && tenantId.equals(String.valueOf(conversation.getTenantId()));
    }
    public static boolean canManage(UUID userId, String role, Conversation conversation) {
        return userId != null && (UserRole.ADMIN.matches(role) || UserRole.DIRECTOR.matches(role));
    }
    public static boolean canBrowseFamilies(String role) {
        return UserRole.parse(role).filter(DIRECTORY_ROLES::contains).isPresent();
    }
}
