package pe.edu.vallegrande.vgmsnotifications.infrastructure.security;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.util.List;
import org.junit.jupiter.api.Test;
import org.springframework.security.core.authority.SimpleGrantedAuthority;

class BusinessRolesTest {

    @Test
    void keepsManagementRoleWhenTokenPutsComplementaryRolesFirst() {
        var authorities = List.of(new SimpleGrantedAuthority("ROLE_OFFLINE_ACCESS"),
                new SimpleGrantedAuthority("ROLE_UMA_AUTHORIZATION"),
                new SimpleGrantedAuthority("ROLE_DIRECTOR"));

        assertEquals("DIRECTOR", BusinessRoles.resolve(authorities));
    }

    @Test
    void highestRankingRoleWinsWhenTokenCarriesSeveralBusinessRoles() {
        var authorities = List.of(new SimpleGrantedAuthority("ROLE_TEACHER"),
                new SimpleGrantedAuthority("ROLE_SECRETARY"),
                new SimpleGrantedAuthority("ROLE_ADMIN"));

        assertEquals("ADMIN", BusinessRoles.resolve(authorities));
    }

    @Test
    void fallsBackWhenTokenCarriesNoBusinessRole() {
        var authorities = List.of(new SimpleGrantedAuthority("ROLE_OFFLINE_ACCESS"));

        assertEquals("STUDENT", BusinessRoles.resolve(authorities));
        assertEquals(null, BusinessRoles.resolve(authorities, null));
    }
}
