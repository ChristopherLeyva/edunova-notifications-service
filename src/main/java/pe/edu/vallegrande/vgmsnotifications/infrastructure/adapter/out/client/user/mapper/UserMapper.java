package pe.edu.vallegrande.vgmsnotifications.infrastructure.adapter.out.client.user.mapper;

import java.util.UUID;
import pe.edu.vallegrande.vgmsnotifications.domain.vo.UserProfile;
import pe.edu.vallegrande.vgmsnotifications.infrastructure.adapter.out.client.user.dto.UserResponse;

public final class UserMapper {

    private UserMapper() {
    }

    public static UserProfile toDomain(UserResponse response) {
        return new UserProfile(parseId(firstPresent(response.userId(), response.id())),
                response.firstName(), response.lastName(), response.tenantId(),
                Boolean.TRUE.equals(response.active()));
    }

    public static String firstPresent(String preferred, String alternative) {
        return preferred != null ? preferred : alternative;
    }

    public static UUID parseId(String id) {
        if (id == null || id.isBlank()) {
            return null;
        }
        try {
            return UUID.fromString(id);
        } catch (IllegalArgumentException e) {
            return null;
        }
    }
}
