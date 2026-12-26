package pe.edu.vallegrande.vgmsnotifications.infrastructure;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.context.ApplicationContext;
import pe.edu.vallegrande.vgmsnotifications.domain.port.in.SendNotificationUseCase;
import pe.edu.vallegrande.vgmsnotifications.infrastructure.persistence.IntegrationTest;

class NotificationsApplicationTests extends IntegrationTest {
    @Autowired
    private ApplicationContext context;

    @Test
    void contextLoads() {
        assertThat(context.getBean(SendNotificationUseCase.class)).isNotNull();
    }
}
