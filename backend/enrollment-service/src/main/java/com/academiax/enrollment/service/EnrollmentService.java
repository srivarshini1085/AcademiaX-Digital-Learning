package com.academiax.enrollment.service;

import com.academiax.enrollment.client.CourseClient;
import com.academiax.enrollment.client.AuthClient;
import com.academiax.enrollment.client.NotificationClient;
import com.academiax.enrollment.client.PaymentClient;
import com.academiax.enrollment.dto.EnrollmentRequest;
import com.academiax.enrollment.dto.EnrollmentResponse;
import com.academiax.enrollment.dto.EnrollmentReportRow;
import com.academiax.enrollment.dto.EnrollmentStatusHistoryResponse;
import com.academiax.enrollment.entity.Enrollment;
import com.academiax.enrollment.entity.EnrollmentStatus;
import com.academiax.enrollment.entity.EnrollmentStatusHistory;
import com.academiax.enrollment.exception.*;
import com.academiax.enrollment.repository.EnrollmentRepository;
import com.academiax.enrollment.repository.EnrollmentStatusHistoryRepository;
import io.github.resilience4j.circuitbreaker.annotation.CircuitBreaker;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.Pageable;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.annotation.Isolation;

import java.math.BigDecimal;
import java.time.Duration;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.*;

@Service
@RequiredArgsConstructor
@Slf4j
@Transactional(readOnly = true)
public class EnrollmentService {

    private final EnrollmentRepository enrollmentRepository;
    private final EnrollmentStatusHistoryRepository historyRepository;
    private final CourseClient courseClient;
    private final AuthClient authClient;
    private final PaymentClient paymentClient;
    private final NotificationClient notificationClient;

    /**
     * Saga Step 1: Hold seat atomically and transition enrollment to SEAT_HELD with a 10-minute hold window.
     */
    @Transactional(isolation = Isolation.READ_COMMITTED)
    @CircuitBreaker(name = "courseService", fallbackMethod = "fallbackHoldSeat")
    public EnrollmentResponse holdSeat(EnrollmentRequest request, Long authenticatedUserId, String userRole) {
        Long studentId = authenticatedUserId;
        if ("ADMIN".equalsIgnoreCase(userRole) && request.getStudentId() != null) {
            studentId = request.getStudentId();
        }

        Long courseId = request.getCourseId();

        // 1. Prevent duplicate active enrollments
        Optional<Enrollment> existingActive = enrollmentRepository.findTopByStudentIdAndCourseIdAndStatusIn(
                studentId, courseId, List.of(EnrollmentStatus.SEAT_HELD, EnrollmentStatus.CONFIRMED, EnrollmentStatus.WAITLISTED));

        if (existingActive.isPresent()) {
            Enrollment current = existingActive.get();
            if (current.getStatus() == EnrollmentStatus.CONFIRMED) {
                throw new DuplicateEnrollmentException("You are already enrolled and confirmed in this course.");
            }
            if (current.getStatus() == EnrollmentStatus.SEAT_HELD) {
                if (current.getHoldExpiresAt() != null && current.getHoldExpiresAt().isBefore(LocalDateTime.now())) {
                    // Lapsed but not yet swept by the expiry job: the seat is still reserved for this enrollment,
                    // so renew the same hold instead of marking it EXPIRED here (which used to leak the seat).
                    current.setHoldExpiresAt(LocalDateTime.now().plusMinutes(10));
                    current.setUpdatedAt(LocalDateTime.now());
                    current = enrollmentRepository.save(current);
                }
                return toResponse(current);
            } else if (current.getStatus() == EnrollmentStatus.WAITLISTED) {
                throw new DuplicateEnrollmentException("You are currently on the waitlist for this course.");
            }
        }

        // 2. Query Course details & verify deadline
        Map<String, Object> course = courseClient.getCourse(courseId);
        if (course == null || Boolean.TRUE.equals(course.get("deleted"))) {
            throw new ResourceNotFoundException("Course not found with id: " + courseId);
        }

        String deadlineStr = (String) course.get("enrollmentDeadline");
        if (deadlineStr != null) {
            LocalDateTime deadline = LocalDateTime.parse(deadlineStr);
            if (deadline.isBefore(LocalDateTime.now())) {
                throw new DeadlinePassedException("Enrollment deadline has passed for course: " + course.get("code"));
            }
        }

        BigDecimal tuitionFee = BigDecimal.valueOf(1500.00);
        Object feeObj = course.get("tuitionFee");
        if (feeObj instanceof Number n) {
            tuitionFee = BigDecimal.valueOf(n.doubleValue());
        }

        // 3. Atomically reserve seat in CourseService
        courseClient.reserveSeat(courseId);

        // 4. Create enrollment in SEAT_HELD status
        LocalDateTime now = LocalDateTime.now();
        LocalDateTime holdExpiry = now.plusMinutes(10);

        Enrollment enrollment = Enrollment.builder()
                .studentId(studentId)
                .courseId(courseId)
                .status(EnrollmentStatus.SEAT_HELD)
                .holdExpiresAt(holdExpiry)
                .tuitionFee(tuitionFee)
                .enrolledAt(now)
                .updatedAt(now)
                .build();

        Enrollment saved = enrollmentRepository.save(enrollment);
        recordTransition(saved, null, EnrollmentStatus.SEAT_HELD, "Seat held for payment");

        // 5. Send in-app notification
        sendNotification(studentId, "Seat Held: Pay within 10 minutes",
                "Your seat for " + course.get("code") + " (" + course.get("title") + ") is reserved. Please complete payment within 10 minutes.",
                "SEAT_HELD");

        return toResponse(saved, course);
    }

    /**
     * Join waitlist if course is full.
     */
    @Transactional
    public EnrollmentResponse joinWaitlist(Long courseId, Long authenticatedUserId, String userRole) {
        Long studentId = authenticatedUserId;
        Optional<Enrollment> existingActive = enrollmentRepository.findTopByStudentIdAndCourseIdAndStatusIn(
                studentId, courseId, List.of(EnrollmentStatus.SEAT_HELD, EnrollmentStatus.CONFIRMED, EnrollmentStatus.WAITLISTED));

        if (existingActive.isPresent()) {
            throw new DuplicateEnrollmentException("You already have an active enrollment or waitlist entry for this course.");
        }

        Map<String, Object> course = courseClient.getCourse(courseId);
        if (course == null || Boolean.TRUE.equals(course.get("deleted"))) {
            throw new ResourceNotFoundException("Course not found with id: " + courseId);
        }

        long currentWaitlistCount = enrollmentRepository.countByCourseIdAndStatus(courseId, EnrollmentStatus.WAITLISTED);
        int newPosition = (int) currentWaitlistCount + 1;

        BigDecimal tuitionFee = BigDecimal.valueOf(1500.00);
        if (course.get("tuitionFee") instanceof Number n) {
            tuitionFee = BigDecimal.valueOf(n.doubleValue());
        }

        Enrollment waitlisted = Enrollment.builder()
                .studentId(studentId)
                .courseId(courseId)
                .status(EnrollmentStatus.WAITLISTED)
                .waitlistPosition(newPosition)
                .tuitionFee(tuitionFee)
                .enrolledAt(LocalDateTime.now())
                .updatedAt(LocalDateTime.now())
                .build();

        Enrollment saved = enrollmentRepository.save(waitlisted);
        recordTransition(saved, null, EnrollmentStatus.WAITLISTED, "Joined course waitlist");

        sendNotification(studentId, "Joined Waitlist: Position #" + newPosition,
                "You joined the waitlist for " + course.get("code") + " at position #" + newPosition + ". You will be auto-notified if a seat opens up.",
                "WAITLISTED");

        return toResponse(saved, course);
    }

    /**
     * Saga Step 2: Payment Confirmed -> transition to CONFIRMED.
     */
    @Transactional
    public EnrollmentResponse confirmEnrollment(Long enrollmentId, Long paymentId) {
        Enrollment enrollment = enrollmentRepository.findById(enrollmentId)
                .orElseThrow(() -> new ResourceNotFoundException("Enrollment not found with id: " + enrollmentId));

        if (!enrollment.getStatus().canTransitionTo(EnrollmentStatus.CONFIRMED)) {
            throw new InvalidStateTransitionException("Cannot confirm enrollment in status: " + enrollment.getStatus());
        }
        if (enrollment.getStatus() == EnrollmentStatus.CONFIRMED) {
            if (Objects.equals(enrollment.getPaymentId(), paymentId)) {
                return toResponse(enrollment, courseOrNull(enrollment.getCourseId()));
            }
            throw new InvalidStateTransitionException("Enrollment has already been confirmed by another payment");
        }

        Map<String, Object> course = courseClient.getCourse(enrollment.getCourseId());
        if (course == null) {
            throw new DownstreamServiceUnavailableException("Course service", new IllegalStateException("Course details unavailable"));
        }
        int durationMonths = course.get("durationMonths") instanceof Number n ? n.intValue() : 3;
        if (durationMonths < 1 || durationMonths > 24) {
            throw new IllegalStateException("Course service returned an invalid duration for course " + enrollment.getCourseId());
        }
        LocalDate startDate = LocalDate.now();
        EnrollmentStatus previousStatus = enrollment.getStatus();
        enrollment.setStatus(EnrollmentStatus.CONFIRMED);
        enrollment.setPaymentId(paymentId);
        enrollment.setStartDate(startDate);
        enrollment.setEndDate(startDate.plusMonths(durationMonths));
        enrollment.setHoldExpiresAt(null);
        enrollment.setUpdatedAt(LocalDateTime.now());
        Enrollment saved = enrollmentRepository.save(enrollment);
        recordTransition(saved, previousStatus, EnrollmentStatus.CONFIRMED, "Payment confirmed");

        sendNotification(saved.getStudentId(), "Enrollment Confirmed!",
                "Your tuition payment was processed successfully. You are officially enrolled in " + courseLabel(saved.getCourseId()) + ".",
                "CONFIRMED");

        return toResponse(saved, course);
    }

    /**
     * Saga Step 2 (Failure): Payment Failed -> Compensating transaction (release seat & promote waitlist).
     */
    @Transactional
    public EnrollmentResponse failEnrollment(Long enrollmentId, String reason) {
        Enrollment enrollment = enrollmentRepository.findById(enrollmentId)
                .orElseThrow(() -> new ResourceNotFoundException("Enrollment not found with id: " + enrollmentId));

        if (!enrollment.getStatus().canTransitionTo(EnrollmentStatus.PAYMENT_FAILED)) {
            return toResponse(enrollment);
        }

        EnrollmentStatus previousStatus = enrollment.getStatus();
        enrollment.setStatus(EnrollmentStatus.PAYMENT_FAILED);
        enrollment.setCancellationReason(reason);
        enrollment.setHoldExpiresAt(null);
        enrollment.setUpdatedAt(LocalDateTime.now());
        Enrollment saved = enrollmentRepository.save(enrollment);
        recordTransition(saved, previousStatus, EnrollmentStatus.PAYMENT_FAILED, reason);

        // Compensating transaction: release seat back to course
        try {
            courseClient.releaseSeat(saved.getCourseId());
        } catch (Exception ex) {
            log.error("Failed to release seat for course {}: {}", saved.getCourseId(), ex.getMessage());
        }

        // Auto-promote first waitlisted student
        promoteNextWaitlistedStudent(saved.getCourseId());

        sendNotification(saved.getStudentId(), "Payment Failed: Seat Released",
                "Your payment was unsuccessful (" + reason + "). The held seat has been released.",
                "PAYMENT_FAILED");

        return toResponse(saved);
    }

    /**
     * Student cancels enrollment or drops course.
     */
    @Transactional
    public void cancelEnrollment(Long enrollmentId, Long authenticatedUserId, String userRole) {
        Enrollment enrollment = enrollmentRepository.findById(enrollmentId)
                .orElseThrow(() -> new ResourceNotFoundException("Enrollment not found with id: " + enrollmentId));

        if (!enrollment.getStatus().canTransitionTo(EnrollmentStatus.CANCELLED)) {
            throw new InvalidStateTransitionException("Enrollment in status " + enrollment.getStatus() + " cannot be cancelled");
        }

        EnrollmentStatus prevStatus = enrollment.getStatus();
        enrollment.setStatus(EnrollmentStatus.CANCELLED);
        enrollment.setCancellationReason("Cancelled by user");
        enrollment.setHoldExpiresAt(null);
        enrollment.setUpdatedAt(LocalDateTime.now());
        enrollmentRepository.save(enrollment);
        recordTransition(enrollment, prevStatus, EnrollmentStatus.CANCELLED, "Cancelled by user");

        if (prevStatus == EnrollmentStatus.SEAT_HELD || prevStatus == EnrollmentStatus.CONFIRMED) {
            try {
                courseClient.releaseSeat(enrollment.getCourseId());
            } catch (Exception ex) {
                log.error("Failed to release seat on cancel: {}", ex.getMessage());
            }
            promoteNextWaitlistedStudent(enrollment.getCourseId());
        }

        sendNotification(enrollment.getStudentId(), "Enrollment Cancelled",
                "Your enrollment in " + courseLabel(enrollment.getCourseId()) + " has been cancelled.",
                "CANCELLED");
    }

    /**
     * Refund enrollment (triggered when Payment is refunded).
     */
    @Transactional
    public void refundEnrollment(Long enrollmentId) {
        Enrollment enrollment = enrollmentRepository.findById(enrollmentId)
                .orElseThrow(() -> new ResourceNotFoundException("Enrollment not found with id: " + enrollmentId));

        if (!enrollment.getStatus().canTransitionTo(EnrollmentStatus.REFUNDED)) {
            throw new InvalidStateTransitionException("Cannot refund enrollment in status: " + enrollment.getStatus());
        }

        EnrollmentStatus previousStatus = enrollment.getStatus();
        enrollment.setStatus(EnrollmentStatus.REFUNDED);
        enrollment.setUpdatedAt(LocalDateTime.now());
        enrollmentRepository.save(enrollment);
        recordTransition(enrollment, previousStatus, EnrollmentStatus.REFUNDED, "Payment refunded");

        try {
            courseClient.releaseSeat(enrollment.getCourseId());
        } catch (Exception ex) {
            log.error("Failed to release seat on refund: {}", ex.getMessage());
        }

        promoteNextWaitlistedStudent(enrollment.getCourseId());

        sendNotification(enrollment.getStudentId(), "Enrollment Refunded",
                "Your enrollment for " + courseLabel(enrollment.getCourseId()) + " has been refunded and the seat has been released.",
                "REFUNDED");
    }

    /**
     * Scheduled Job: Scans for expired seat holds every 10 seconds and executes compensating transaction.
     */
    @Scheduled(fixedDelay = 10000)
    @Transactional(isolation = Isolation.READ_COMMITTED)
    public void expireSeatHolds() {
        LocalDateTime now = LocalDateTime.now();
        List<Enrollment> expiredHolds = enrollmentRepository.findByStatusAndHoldExpiresAtBefore(EnrollmentStatus.SEAT_HELD, now);

        if (!expiredHolds.isEmpty()) {
            log.info("Processing {} expired seat holds", expiredHolds.size());
            for (Enrollment hold : expiredHolds) {
                try {
                    // Both enrollment instances run this job; only the one that wins the claim releases the seat.
                    if (enrollmentRepository.claimExpiredHold(hold.getId(), "Seat hold expired after 10 minutes without payment", now) == 0) {
                        continue;
                    }
                    recordTransition(hold, EnrollmentStatus.SEAT_HELD, EnrollmentStatus.EXPIRED,
                            "Seat hold expired after 10 minutes without payment");

                    courseClient.releaseSeat(hold.getCourseId());
                    promoteNextWaitlistedStudent(hold.getCourseId());

                    sendNotification(hold.getStudentId(), "Seat Hold Expired",
                            "Your 10-minute hold for " + courseLabel(hold.getCourseId()) + " has expired. The seat has been released.",
                            "EXPIRED");
                } catch (Exception e) {
                    log.error("Error expiring hold {}: {}", hold.getId(), e.getMessage());
                }
            }
        }
    }

    @Scheduled(fixedDelay = 60000)
    @Transactional(isolation = Isolation.READ_COMMITTED)
    public void completeExpiredAccess() {
        LocalDate today = LocalDate.now();
        LocalDateTime now = LocalDateTime.now();
        for (Enrollment enrollment : enrollmentRepository.findByStatusAndEndDateBefore(
                EnrollmentStatus.CONFIRMED, today)) {
            if (enrollmentRepository.claimCompletedAccess(enrollment.getId(), today, now) == 0) {
                continue;
            }
            recordTransition(enrollment, EnrollmentStatus.CONFIRMED, EnrollmentStatus.COMPLETED,
                    "Course access period ended");
            sendNotification(enrollment.getStudentId(), "Course access completed",
                    "Your access period for " + courseLabel(enrollment.getCourseId()) + " has ended.",
                    "COMPLETED");
        }
    }

    /**
     * Waitlist promotion helper: automatically promotes first student on the waitlist to SEAT_HELD.
     */
    @Transactional
    public void promoteNextWaitlistedStudent(Long courseId) {
        try {
            List<Enrollment> waitlisted = enrollmentRepository.findByCourseIdAndStatusOrderByEnrolledAtAsc(courseId, EnrollmentStatus.WAITLISTED);
            if (!waitlisted.isEmpty()) {
                Enrollment firstInLine = waitlisted.get(0);
                log.info("Promoting waitlisted student {} to SEAT_HELD for course {}", firstInLine.getStudentId(), courseId);

                // Claim first (single winner across instances), then reserve the freed seat; undo the claim if that fails.
                LocalDateTime now = LocalDateTime.now();
                if (enrollmentRepository.claimWaitlistPromotion(firstInLine.getId(), now.plusMinutes(10), now) == 0) {
                    return;
                }
                recordTransition(firstInLine, EnrollmentStatus.WAITLISTED, EnrollmentStatus.SEAT_HELD,
                        "Promoted from the waitlist");
                try {
                    courseClient.reserveSeat(courseId);
                } catch (Exception reserveFailed) {
                    if (enrollmentRepository.revertWaitlistPromotion(firstInLine.getId(), LocalDateTime.now()) > 0) {
                        recordTransition(firstInLine, EnrollmentStatus.SEAT_HELD, EnrollmentStatus.WAITLISTED,
                                "Promotion reverted because the course seat could not be reserved");
                    }
                    throw reserveFailed;
                }

                // Re-order remaining waitlist entries
                for (int i = 1; i < waitlisted.size(); i++) {
                    Enrollment other = waitlisted.get(i);
                    other.setWaitlistPosition(i);
                    enrollmentRepository.save(other);
                }

                sendNotification(firstInLine.getStudentId(), "Promoted from Waitlist!",
                        "A seat opened up for " + courseLabel(courseId) + "! You have been promoted to a 10-minute seat hold. Please pay to confirm.",
                        "WAITLIST_PROMOTED");
            }
        } catch (Exception ex) {
            log.warn("Waitlist promotion could not be completed for course {}: {}", courseId, ex.getMessage());
        }
    }

    @Transactional(readOnly = true)
    public EnrollmentResponse getEnrollment(Long id, Long authenticatedUserId, String userRole) {
        Enrollment enrollment = enrollmentRepository.findById(id)
                .orElseThrow(() -> new ResourceNotFoundException("Enrollment not found with id: " + id));

        return toResponse(enrollment, courseOrNull(enrollment.getCourseId()));
    }

    @Transactional(readOnly = true)
    public List<EnrollmentResponse> getByStudentId(Long studentId, Long authenticatedUserId, String userRole) {
        // Attach course code/title so "My enrollments" can render without one request per row from the browser.
        Map<Long, Map<String, Object>> courses = new HashMap<>();
        return enrollmentRepository.findByStudentId(studentId).stream()
                .sorted(Comparator.comparing(Enrollment::getUpdatedAt, Comparator.nullsLast(Comparator.reverseOrder())))
                .map(e -> toResponse(e, courses.computeIfAbsent(e.getCourseId(), this::courseOrNull)))
                .toList();
    }

    @Transactional(readOnly = true)
    public List<EnrollmentResponse> getRoster(Long courseId, Long authenticatedUserId, String userRole) {
        Map<String, Object> course = courseClient.getCourse(courseId);
        return enrollmentRepository.findByCourseId(courseId).stream()
                .filter(e -> e.getStatus() == EnrollmentStatus.CONFIRMED || e.getStatus() == EnrollmentStatus.SEAT_HELD
                        || e.getStatus() == EnrollmentStatus.WAITLISTED)
                .map(e -> toResponse(e, course))
                .toList();
    }

    /** "PHY401 Quantum Mechanics" for notification text, or "course #9" if course-service is unreachable. */
    private String courseLabel(Long courseId) {
        Map<String, Object> course = courseOrNull(courseId);
        return course != null ? course.get("code") + " " + course.get("title") : "course #" + courseId;
    }

    private Map<String, Object> courseOrNull(Long courseId) {
        try {
            return courseClient.getCourse(courseId);
        } catch (Exception ex) {
            log.debug("Course {} unavailable while listing enrollments: {}", courseId, ex.getMessage());
            return null;
        }
    }

    @Transactional(readOnly = true)
    public Page<EnrollmentResponse> searchEnrollments(EnrollmentStatus status, Long courseId, Long studentId, Pageable pageable) {
        return enrollmentRepository.searchEnrollments(status, courseId, studentId, pageable).map(this::toResponse);
    }

    @Transactional(readOnly = true)
    public Page<EnrollmentReportRow> getAdminReport(Long courseId, EnrollmentStatus status, String search,
                                                    Long studentId, Pageable pageable) {
        List<Map<String, Object>> matchingUsers = null;
        if (search != null && !search.isBlank()) {
            try {
                matchingUsers = authClient.searchStudents(search.trim());
            } catch (Exception ex) {
                log.warn("Auth service unavailable while searching enrollment report: {}", ex.getMessage());
            }
        }

        Page<Enrollment> enrollments;
        if (matchingUsers != null) {
            List<Long> matchingIds = matchingUsers.stream()
                    .map(user -> numberAsLong(user.get("id")))
                    .filter(Objects::nonNull).distinct().toList();
            if (matchingIds.isEmpty()) {
                return Page.empty(pageable);
            }
            if (studentId != null) {
                matchingIds = matchingIds.stream().filter(studentId::equals).toList();
                if (matchingIds.isEmpty()) return Page.empty(pageable);
            }
            enrollments = enrollmentRepository.searchAdminEnrollmentsByStudents(
                    status, courseId, matchingIds, pageable);
        } else {
            enrollments = enrollmentRepository.searchAdminEnrollments(status, courseId, studentId, pageable);
        }

        List<Enrollment> rows = enrollments.getContent();
        List<Long> studentIds = rows.stream().map(Enrollment::getStudentId).distinct().toList();
        List<Long> courseIds = rows.stream().map(Enrollment::getCourseId).distinct().toList();
        List<Long> paymentIds = rows.stream().map(Enrollment::getPaymentId).filter(Objects::nonNull).distinct().toList();
        Map<Long, Map<String, Object>> students = batchLookup("auth", studentIds, authClient::getUsersByIds);
        Map<Long, Map<String, Object>> courses = batchLookup("course", courseIds, courseClient::getCoursesByIds);
        Map<Long, Map<String, Object>> payments = batchLookup("payment", paymentIds, paymentClient::getPaymentsByIds);

        List<EnrollmentReportRow> reportRows = rows.stream().map(enrollment -> {
            Map<String, Object> student = students.get(enrollment.getStudentId());
            Map<String, Object> course = courses.get(enrollment.getCourseId());
            Map<String, Object> payment = payments.get(enrollment.getPaymentId());
            return new EnrollmentReportRow(
                    enrollment.getId(),
                    enrollment.getStudentId(),
                    valueOrUnavailable(student, "name"),
                    valueOrUnavailable(student, "email"),
                    enrollment.getCourseId(),
                    valueOrUnavailable(course, "code"),
                    valueOrUnavailable(course, "title"),
                    enrollment.getStatus(),
                    enrollment.getEnrolledAt(),
                    enrollment.getStartDate(),
                    enrollment.getEndDate(),
                    numberAsInteger(course == null ? null : course.get("durationMonths")),
                    payment != null && payment.get("amount") != null
                            ? new BigDecimal(String.valueOf(payment.get("amount"))) : enrollment.getTuitionFee(),
                    enrollment.getPaymentId() == null ? "—"
                            : payment == null ? "unavailable" : valueOrUnavailable(payment, "paymentMethod"),
                    enrollment.getPaymentId() == null ? ""
                            : payment == null ? "unavailable" : nullableText(payment.get("utr")),
                    parseDateTime(payment == null ? null : payment.get("paidAt")));
        }).toList();
        return new PageImpl<>(reportRows, pageable, enrollments.getTotalElements());
    }

    @Transactional(readOnly = true)
    public Map<String, Object> getAdminSummary() {
        Map<EnrollmentStatus, Long> counts = new EnumMap<>(EnrollmentStatus.class);
        enrollmentRepository.countEnrollmentsByStatus()
                .forEach(row -> counts.put((EnrollmentStatus) row[0], ((Number) row[1]).longValue()));
        Map<String, Object> summary = new HashMap<>();
        try {
            summary.put("totalStudents", authClient.getUserStats().get("totalStudents"));
        } catch (Exception ex) {
            log.warn("Auth service unavailable while loading enrollment summary: {}", ex.getMessage());
            summary.put("totalStudents", "unavailable");
        }
        summary.put("totalEnrollments", enrollmentRepository.count());
        summary.put("confirmed", counts.getOrDefault(EnrollmentStatus.CONFIRMED, 0L));
        summary.put("pending", counts.getOrDefault(EnrollmentStatus.SEAT_HELD, 0L));
        summary.put("waitlisted", counts.getOrDefault(EnrollmentStatus.WAITLISTED, 0L));

        try {
            Map<String, Object> payments = paymentClient.getAdminSummary();
            summary.put("revenueTotal", payments.get("revenueTotal"));
            summary.put("revenueByPaymentMethod", payments.get("revenueByPaymentMethod"));
        } catch (Exception ex) {
            log.warn("Payment service unavailable while loading enrollment summary: {}", ex.getMessage());
            summary.put("revenueTotal", "unavailable");
            summary.put("revenueByPaymentMethod", "unavailable");
        }

        List<Object[]> countsByCourse = enrollmentRepository.countEnrollmentsByCourse();
        List<Long> courseIds = countsByCourse.stream().map(row -> ((Number) row[0]).longValue()).toList();
        Map<Long, Map<String, Object>> courses = batchLookup("course", courseIds, courseClient::getCoursesByIds);
        summary.put("enrollmentsPerCourse", countsByCourse.stream().map(row -> {
            Long id = ((Number) row[0]).longValue();
            Map<String, Object> course = courses.get(id);
            return Map.of("courseId", id,
                    "courseCode", valueOrUnavailable(course, "code"),
                    "courseTitle", valueOrUnavailable(course, "title"),
                    "enrollments", ((Number) row[1]).longValue());
        }).toList());
        return summary;
    }

    private Map<Long, Map<String, Object>> batchLookup(
            String service, List<Long> ids,
            java.util.function.Function<List<Long>, List<Map<String, Object>>> lookup) {
        if (ids.isEmpty()) return Map.of();
        try {
            List<Map<String, Object>> result = lookup.apply(ids);
            Map<Long, Map<String, Object>> mapped = new HashMap<>();
            if (result != null) {
                for (Map<String, Object> item : result) {
                    Long id = numberAsLong(item.get("id"));
                    if (id != null) mapped.put(id, item);
                }
            }
            return mapped;
        } catch (Exception ex) {
            log.warn("{} service unavailable while enriching admin report: {}", service, ex.getMessage());
            return Map.of();
        }
    }

    private String valueOrUnavailable(Map<String, Object> source, String key) {
        Object value = source == null ? null : source.get(key);
        return value == null ? "unavailable" : String.valueOf(value);
    }

    private String nullableText(Object value) {
        return value == null ? "" : String.valueOf(value);
    }

    private Long numberAsLong(Object value) {
        return value instanceof Number number ? number.longValue() : null;
    }

    private Integer numberAsInteger(Object value) {
        return value instanceof Number number ? number.intValue() : null;
    }

    private LocalDateTime parseDateTime(Object value) {
        if (value == null) return null;
        try {
            return LocalDateTime.parse(String.valueOf(value));
        } catch (java.time.format.DateTimeParseException ex) {
            log.warn("Could not parse payment timestamp from report response: {}", value);
            return null;
        }
    }

    @Transactional(readOnly = true)
    public Map<String, Object> countActiveEnrollments(Long courseId) {
        long count = enrollmentRepository.countByCourseIdAndStatusIn(
                courseId, List.of(EnrollmentStatus.SEAT_HELD, EnrollmentStatus.CONFIRMED));
        return Map.of("courseId", courseId, "activeCount", count);
    }

    @Transactional(readOnly = true)
    public Map<String, Object> getEnrollmentStats() {
        Map<String, Object> stats = new HashMap<>();
        Map<EnrollmentStatus, Long> counts = new EnumMap<>(EnrollmentStatus.class);
        enrollmentRepository.countEnrollmentsByStatus()
                .forEach(row -> counts.put((EnrollmentStatus) row[0], ((Number) row[1]).longValue()));
        stats.put("totalConfirmed", counts.getOrDefault(EnrollmentStatus.CONFIRMED, 0L));
        stats.put("totalHeld", counts.getOrDefault(EnrollmentStatus.SEAT_HELD, 0L));
        stats.put("totalWaitlisted", counts.getOrDefault(EnrollmentStatus.WAITLISTED, 0L));
        stats.put("totalExpired", counts.getOrDefault(EnrollmentStatus.EXPIRED, 0L));
        stats.put("totalCancelled", counts.getOrDefault(EnrollmentStatus.CANCELLED, 0L));
        stats.put("totalEnrollments", counts.values().stream().mapToLong(Long::longValue).sum());
        return stats;
    }

    @Transactional(readOnly = true)
    public Page<EnrollmentStatusHistoryResponse> getStatusHistory(Long enrollmentId, Pageable pageable) {
        if (!enrollmentRepository.existsById(enrollmentId)) {
            throw new ResourceNotFoundException("Enrollment not found with id: " + enrollmentId);
        }
        return historyRepository.findHistory(enrollmentId, pageable).map(history ->
                new EnrollmentStatusHistoryResponse(history.getId(), enrollmentId,
                        history.getFromStatus(), history.getToStatus(), history.getReason(),
                        history.getCreatedAt()));
    }

    private void recordTransition(Enrollment enrollment, EnrollmentStatus from, EnrollmentStatus to, String reason) {
        EnrollmentStatusHistory history = EnrollmentStatusHistory.builder()
                .enrollment(enrollment)
                .fromStatus(from)
                .toStatus(to)
                .reason(reason)
                .build();
        historyRepository.save(history);
    }

    private void sendNotification(Long userId, String title, String message, String type) {
        try {
            Map<String, Object> payload = new HashMap<>();
            payload.put("userId", userId);
            payload.put("title", title);
            payload.put("message", message);
            payload.put("type", type);
            notificationClient.sendNotification(payload);
        } catch (Exception ex) {
            log.debug("Notification client unavailable: {}", ex.getMessage());
        }
    }

    private EnrollmentResponse toResponse(Enrollment enrollment) {
        return toResponse(enrollment, null);
    }

    private EnrollmentResponse toResponse(Enrollment enrollment, Map<String, Object> courseData) {
        Long secondsRemaining = null;
        if (enrollment.getStatus() == EnrollmentStatus.SEAT_HELD && enrollment.getHoldExpiresAt() != null) {
            long remaining = Duration.between(LocalDateTime.now(), enrollment.getHoldExpiresAt()).getSeconds();
            secondsRemaining = Math.max(0, remaining);
        }

        String courseCode = null;
        String courseTitle = null;
        Integer credits = null;
        Integer durationMonths = null;

        if (courseData != null) {
            courseCode = (String) courseData.get("code");
            courseTitle = (String) courseData.get("title");
            if (courseData.get("credits") instanceof Number n) {
                credits = n.intValue();
            }
            if (courseData.get("durationMonths") instanceof Number n) {
                durationMonths = n.intValue();
            }
        }

        return EnrollmentResponse.builder()
                .id(enrollment.getId())
                .studentId(enrollment.getStudentId())
                .courseId(enrollment.getCourseId())
                .status(enrollment.getStatus())
                .holdExpiresAt(enrollment.getHoldExpiresAt())
                .secondsRemaining(secondsRemaining)
                .paymentId(enrollment.getPaymentId())
                .paymentStatus(enrollment.getStatus() == EnrollmentStatus.CONFIRMED ? "SUCCESS" : null)
                .tuitionFee(enrollment.getTuitionFee())
                .waitlistPosition(enrollment.getWaitlistPosition())
                .cancellationReason(enrollment.getCancellationReason())
                .courseCode(courseCode)
                .courseTitle(courseTitle)
                .credits(credits)
                .durationMonths(durationMonths)
                .startDate(enrollment.getStartDate())
                .endDate(enrollment.getEndDate())
                .enrolledAt(enrollment.getEnrolledAt())
                .updatedAt(enrollment.getUpdatedAt())
                .build();
    }

    public EnrollmentResponse fallbackHoldSeat(EnrollmentRequest request, Long authenticatedUserId, String userRole, Exception ex) {
        // Business exceptions should never be swallowed by the fallback
        if (ex instanceof CourseFullException ||
            ex instanceof DuplicateEnrollmentException ||
            ex instanceof DeadlinePassedException ||
            ex instanceof ResourceNotFoundException ||
            ex instanceof ForbiddenException ||
            ex instanceof ConflictException ||
            ex instanceof IllegalArgumentException) {
            if (ex instanceof RuntimeException re) throw re;
            throw new RuntimeException(ex);
        }
        log.error("Circuit breaker triggered for holdSeat: {}", ex.getMessage());
        throw new DownstreamServiceUnavailableException("Course service", ex);
    }
}
