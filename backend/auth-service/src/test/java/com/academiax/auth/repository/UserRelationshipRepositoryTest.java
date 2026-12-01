package com.academiax.auth.repository;

import com.academiax.auth.config.JpaAuditingConfiguration;
import com.academiax.auth.entity.RefreshToken;
import com.academiax.auth.entity.User;
import com.academiax.auth.entity.UserRole;
import com.academiax.auth.repository.RefreshTokenRepository;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.orm.jpa.DataJpaTest;
import org.springframework.context.annotation.Import;
import org.springframework.test.context.ActiveProfiles;

import java.time.LocalDateTime;

import static org.assertj.core.api.Assertions.assertThat;

@DataJpaTest(properties = {
        "spring.datasource.url=jdbc:h2:mem:auth_relationships;DB_CLOSE_DELAY=-1;MODE=MySQL",
        "spring.jpa.hibernate.ddl-auto=validate"
})
@ActiveProfiles("test")
@Import(JpaAuditingConfiguration.class)
class UserRelationshipRepositoryTest {
    @Autowired
    private UserRepository userRepository;

    @Autowired
    private RefreshTokenRepository refreshTokenRepository;

    @Test
    void refreshTokenReferencesUserAndRoleAggregateCounts() {
        User user = userRepository.save(User.builder()
                .name("Test Student")
                .email("student@example.test")
                .passwordHash("hash")
                .role(UserRole.STUDENT)
                .department("Science")
                .active(true)
                .failedLoginAttempts(0)
                .build());
        RefreshToken token = refreshTokenRepository.save(RefreshToken.builder()
                .user(user)
                .tokenHash("a".repeat(64))
                .familyId("family")
                .revoked(false)
                .expiresAt(LocalDateTime.now().plusDays(1))
                .build());

        assertThat(refreshTokenRepository.findById(token.getId()).orElseThrow().getUser().getId())
                .isEqualTo(user.getId());
        assertThat(userRepository.countUsersByRole())
                .anySatisfy(row -> {
                    assertThat(row[0]).isEqualTo(UserRole.STUDENT);
                    assertThat(((Number) row[1]).longValue()).isEqualTo(1);
                });
    }
}
