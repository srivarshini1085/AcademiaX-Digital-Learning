package com.academiax.enrollment.dto;

import com.academiax.enrollment.entity.EnrollmentStatus;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;

public record EnrollmentReportRow(
        Long enrollmentId,
        Long studentId,
        String studentName,
        String studentEmail,
        Long courseId,
        String courseCode,
        String courseTitle,
        EnrollmentStatus status,
        LocalDateTime enrolledAt,
        LocalDate startDate,
        LocalDate endDate,
        Integer durationMonths,
        BigDecimal amount,
        String paymentMethod,
        String utr,
        LocalDateTime paidAt) {
}
