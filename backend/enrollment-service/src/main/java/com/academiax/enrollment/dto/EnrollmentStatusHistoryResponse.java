package com.academiax.enrollment.dto;

import com.academiax.enrollment.entity.EnrollmentStatus;

import java.time.LocalDateTime;

public record EnrollmentStatusHistoryResponse(Long id, Long enrollmentId, EnrollmentStatus fromStatus,
                                              EnrollmentStatus toStatus, String reason, LocalDateTime changedAt) {
}
