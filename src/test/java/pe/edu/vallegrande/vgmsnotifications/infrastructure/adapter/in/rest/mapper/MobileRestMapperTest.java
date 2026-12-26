package pe.edu.vallegrande.vgmsnotifications.infrastructure.adapter.in.rest.mapper;

import static org.assertj.core.api.Assertions.assertThat;

import com.fasterxml.jackson.databind.ObjectMapper;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import pe.edu.vallegrande.vgmsnotifications.domain.model.MobileSession;

class MobileRestMapperTest {

    @Test
    void sessionResponseKeepsMobileContractWithoutLeakingRefreshToken() throws Exception {
        MobileSession session = new MobileSession();
        session.setId(UUID.randomUUID());
        session.setActive(true);
        session.setRefreshToken("private-token");

        String json = new ObjectMapper().writeValueAsString(new MobileRestMapper().toSession(session));

        assertThat(json)
                .contains("\"isActive\":true", session.getId().toString())
                .doesNotContain("private-token", "refreshToken");
    }
}