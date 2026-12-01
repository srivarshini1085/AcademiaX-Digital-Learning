package com.academiax.notification.repository;

import com.academiax.notification.config.JpaAuditingConfiguration;
import com.academiax.notification.entity.Notification;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.orm.jpa.DataJpaTest;
import org.springframework.context.annotation.Import;
import org.springframework.data.domain.PageRequest;
import org.springframework.test.context.ActiveProfiles;

import static org.assertj.core.api.Assertions.assertThat;

@DataJpaTest(properties = {
        "spring.datasource.url=jdbc:h2:mem:notification_relationships;DB_CLOSE_DELAY=-1;MODE=MySQL",
        "spring.jpa.hibernate.ddl-auto=validate"
})
@ActiveProfiles("test")
@Import(JpaAuditingConfiguration.class)
class NotificationQueryRepositoryTest {
    @Autowired
    private NotificationRepository notificationRepository;

    @Test
    void searchesNotificationsAndCountsUnread() {
        notificationRepository.save(Notification.builder()
                .userId(42L)
                .title("Course update")
                .message("Your course was updated")
                .type("INFO")
                .readStatus(false)
                .build());

        assertThat(notificationRepository.searchNotifications(42L, false, "course", PageRequest.of(0, 10))
                .getContent()).hasSize(1);
        assertThat(notificationRepository.countUnreadByUser(42L)).isEqualTo(1);
    }
}
