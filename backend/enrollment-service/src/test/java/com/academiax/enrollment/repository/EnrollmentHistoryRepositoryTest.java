package com.academiax.enrollment.repository;

import com.academiax.enrollment.config.JpaAuditingConfiguration;
import com.academiax.enrollment.entity.Enrollment;
import com.academiax.enrollment.entity.EnrollmentStatus;
import com.academiax.enrollment.entity.EnrollmentStatusHistory;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.orm.jpa.DataJpaTest;
import org.springframework.context.annotation.Import;
import org.springframework.data.domain.PageRequest;
import org.springframework.test.context.ActiveProfiles;

import java.time.LocalDateTime;

import static org.assertj.core.api.Assertions.assertThat;

@DataJpaTest(properties = {
        "spring.datasource.url=jdbc:h2:mem:enrollment_relationships;DB_CLOSE_DELAY=-1;MODE=MySQL",
        "spring.jpa.hibernate.ddl-auto=validate"
})
@ActiveProfiles("test")
@Import(JpaAuditingConfiguration.class)
class EnrollmentHistoryRepositoryTest {
    @Autowired
    private EnrollmentRepository enrollmentRepository;

    @Autowired
    private EnrollmentStatusHistoryRepository historyRepository;

    @Test
    void storesHistoryForEnrollmentAndSupportsStatusAggregate() {
        Enrollment enrollment = enrollmentRepository.save(Enrollment.builder()
                .studentId(10L)
                .courseId(20L)
                .status(EnrollmentStatus.SEAT_HELD)
                .enrolledAt(LocalDateTime.now())
                .build());
        historyRepository.save(EnrollmentStatusHistory.builder()
                .enrollment(enrollment)
                .toStatus(EnrollmentStatus.SEAT_HELD)
                .reason("Initial hold")
                .build());

        assertThat(historyRepository.findHistory(enrollment.getId(), PageRequest.of(0, 10)).getContent())
                .extracting(EnrollmentStatusHistory::getToStatus)
                .containsExactly(EnrollmentStatus.SEAT_HELD);
        assertThat(enrollmentRepository.countEnrollmentsByStatus())
                .anySatisfy(row -> {
                    assertThat(row[0]).isEqualTo(EnrollmentStatus.SEAT_HELD);
                    assertThat(((Number) row[1]).longValue()).isEqualTo(1);
                });
    }
}
