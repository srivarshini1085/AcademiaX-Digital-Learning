package com.academiax.enrollment.repository;

import com.academiax.enrollment.entity.EnrollmentStatusHistory;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface EnrollmentStatusHistoryRepository extends JpaRepository<EnrollmentStatusHistory, Long> {
    @Query("SELECT h FROM EnrollmentStatusHistory h WHERE h.enrollment.id = :enrollmentId")
    Page<EnrollmentStatusHistory> findHistory(@Param("enrollmentId") Long enrollmentId, Pageable pageable);
}
