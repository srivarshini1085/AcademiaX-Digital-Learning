package com.academiax.enrollment.controller;

import com.academiax.enrollment.dto.EnrollmentRequest;
import com.academiax.enrollment.dto.EnrollmentResponse;
import com.academiax.enrollment.dto.EnrollmentReportRow;
import com.academiax.enrollment.dto.EnrollmentStatusHistoryResponse;
import com.academiax.enrollment.dto.PageResponse;
import com.academiax.enrollment.entity.EnrollmentStatus;
import com.academiax.enrollment.exception.ForbiddenException;
import com.academiax.enrollment.exception.UnauthorizedException;
import com.academiax.enrollment.service.EnrollmentService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.servlet.support.ServletUriComponentsBuilder;
import org.springframework.web.bind.annotation.*;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;

import java.util.List;
import java.util.Map;
import java.util.Set;

@RestController
@RequestMapping("/enrollments")
@RequiredArgsConstructor
@Validated
@Tag(name = "Enrollments", description = "Course enrollment saga, seat holds, waitlist, and lifecycle management")
public class EnrollmentController {

    private final EnrollmentService enrollmentService;

    @PostMapping
    @PreAuthorize("hasAnyRole('STUDENT', 'ADMIN')")
    @SecurityRequirement(name = "bearerAuth")
    @Operation(summary = "Hold a seat in a course for 10 minutes (Saga Step 1)")
    public ResponseEntity<EnrollmentResponse> holdSeat(
            @Valid @RequestBody EnrollmentRequest request,
            @RequestHeader(value = "X-User-Id", required = false) Long userId,
            @RequestHeader(value = "X-User-Role", required = false) String role) {
        EnrollmentResponse response = enrollmentService.holdSeat(request, userId, role);
        return ResponseEntity.created(ServletUriComponentsBuilder.fromCurrentContextPath()
                .path("/enrollments/{id}")
                .buildAndExpand(response.getId()).toUri()).body(response);
    }

    @PostMapping("/waitlist")
    @PreAuthorize("hasRole('STUDENT')")
    @SecurityRequirement(name = "bearerAuth")
    @Operation(summary = "Join course waitlist when seats are full")
    public ResponseEntity<EnrollmentResponse> joinWaitlist(
            @RequestParam Long courseId,
            @RequestHeader(value = "X-User-Id", required = false) Long userId,
            @RequestHeader(value = "X-User-Role", required = false) String role) {
        EnrollmentResponse response = enrollmentService.joinWaitlist(courseId, userId, role);
        return ResponseEntity.created(ServletUriComponentsBuilder.fromCurrentRequest()
                .path("/{id}").buildAndExpand(response.getId()).toUri()).body(response);
    }

    @GetMapping
    @PreAuthorize("hasRole('ADMIN')")
    @SecurityRequirement(name = "bearerAuth")
    @Operation(summary = "Search enrollments across all students (ADMIN only)")
    public ResponseEntity<PageResponse<EnrollmentResponse>> getEnrollments(
            @RequestParam(required = false) EnrollmentStatus status,
            @RequestParam(required = false) Long courseId,
            @RequestParam(required = false) Long studentId,
            @RequestParam(defaultValue = "0") @Min(0) int page,
            @RequestParam(defaultValue = "10") @Min(1) @Max(100) int size,
            @RequestHeader(value = "X-User-Role", required = false) String role) {
        if (!"ADMIN".equalsIgnoreCase(role)) {
            throw new ForbiddenException("Only administrators can view all enrollments");
        }
        PageRequest pageRequest = PageRequest.of(page, size, Sort.by(Sort.Direction.DESC, "id"));
        return ResponseEntity.ok(PageResponse.from(enrollmentService.searchEnrollments(status, courseId, studentId, pageRequest)));
    }

    @GetMapping("/my")
    @PreAuthorize("hasRole('STUDENT')")
    @SecurityRequirement(name = "bearerAuth")
    @Operation(summary = "Get enrollments for the logged-in student")
    public ResponseEntity<List<EnrollmentResponse>> getMyEnrollments(
            @RequestHeader(value = "X-User-Id", required = false) Long userId,
            @RequestHeader(value = "X-User-Role", required = false) String role) {
        if (userId == null) {
            throw new UnauthorizedException("Authentication required");
        }
        return ResponseEntity.ok(enrollmentService.getByStudentId(userId, userId, role));
    }

    @GetMapping("/course/{courseId}/roster")
    @PreAuthorize("hasRole('ADMIN') or @ownership.managesCourse(#courseId, authentication)")
    @SecurityRequirement(name = "bearerAuth")
    @Operation(summary = "Roster of a course: held, confirmed and waitlisted students (ADMIN or the course's own instructor)")
    public ResponseEntity<List<EnrollmentResponse>> getRoster(
            @PathVariable Long courseId,
            @RequestHeader(value = "X-User-Id", required = false) Long userId,
            @RequestHeader(value = "X-User-Role", required = false) String role) {
        return ResponseEntity.ok(enrollmentService.getRoster(courseId, userId, role));
    }

    @GetMapping("/student/{studentId}")
    @PreAuthorize("hasRole('ADMIN') or @ownership.isCurrentUser(#studentId, authentication)")
    @SecurityRequirement(name = "bearerAuth")
    @Operation(summary = "Get enrollments for a specific student (Student himself or ADMIN)")
    public ResponseEntity<List<EnrollmentResponse>> getByStudentId(
            @PathVariable Long studentId,
            @RequestHeader(value = "X-User-Id", required = false) Long userId,
            @RequestHeader(value = "X-User-Role", required = false) String role) {
        return ResponseEntity.ok(enrollmentService.getByStudentId(studentId, userId, role));
    }

    @GetMapping("/{id}")
    @PreAuthorize("hasRole('ADMIN') or @ownership.ownsEnrollment(#id, authentication)")
    @SecurityRequirement(name = "bearerAuth")
    @Operation(summary = "Get enrollment details by ID")
    public ResponseEntity<EnrollmentResponse> getById(
            @PathVariable Long id,
            @RequestHeader(value = "X-User-Id", required = false) Long userId,
            @RequestHeader(value = "X-User-Role", required = false) String role) {
        return ResponseEntity.ok(enrollmentService.getEnrollment(id, userId, role));
    }

    @GetMapping("/{id}/history")
    @PreAuthorize("hasRole('ADMIN') or @ownership.ownsEnrollment(#id, authentication)")
    @SecurityRequirement(name = "bearerAuth")
    @Operation(summary = "Get the ordered status history for an enrollment")
    public ResponseEntity<PageResponse<EnrollmentStatusHistoryResponse>> getStatusHistory(
            @PathVariable Long id,
            @RequestParam(defaultValue = "0") @Min(0) int page,
            @RequestParam(defaultValue = "50") @Min(1) @Max(100) int size) {
        Sort sort = Sort.by(Sort.Order.asc("createdAt"), Sort.Order.asc("id"));
        return ResponseEntity.ok(PageResponse.from(enrollmentService.getStatusHistory(
                id, PageRequest.of(page, size, sort))));
    }

    @PutMapping("/{id}/cancel")
    @PreAuthorize("hasRole('ADMIN') or @ownership.ownsEnrollment(#id, authentication)")
    @SecurityRequirement(name = "bearerAuth")
    @Operation(summary = "Cancel enrollment, release seat, and promote waitlist")
    public ResponseEntity<Void> cancelEnrollment(
            @PathVariable Long id,
            @RequestHeader(value = "X-User-Id", required = false) Long userId,
            @RequestHeader(value = "X-User-Role", required = false) String role) {
        enrollmentService.cancelEnrollment(id, userId, role);
        return ResponseEntity.noContent().build();
    }

    @DeleteMapping("/{id}")
    @PreAuthorize("hasRole('ADMIN') or @ownership.ownsEnrollment(#id, authentication)")
    @SecurityRequirement(name = "bearerAuth")
    @Operation(summary = "Cancel enrollment (DELETE alias)")
    public ResponseEntity<Void> deleteEnrollment(
            @PathVariable Long id,
            @RequestHeader(value = "X-User-Id", required = false) Long userId,
            @RequestHeader(value = "X-User-Role", required = false) String role) {
        enrollmentService.cancelEnrollment(id, userId, role);
        return ResponseEntity.noContent().build();
    }

    @PutMapping("/{id}/confirm")
    @PreAuthorize("hasRole('INTERNAL')")
    @Operation(summary = "Confirm enrollment upon payment success (Internal Feign endpoint)")
    public ResponseEntity<EnrollmentResponse> confirmEnrollment(
            @PathVariable("id") Long id,
            @RequestParam("paymentId") Long paymentId) {
        return ResponseEntity.ok(enrollmentService.confirmEnrollment(id, paymentId));
    }

    @PutMapping("/{id}/fail")
    @PreAuthorize("hasRole('INTERNAL')")
    @Operation(summary = "Mark enrollment failed upon payment failure (Internal Feign endpoint)")
    public ResponseEntity<EnrollmentResponse> failEnrollment(
            @PathVariable("id") Long id,
            @RequestParam(value = "reason", defaultValue = "Payment failed") String reason) {
        return ResponseEntity.ok(enrollmentService.failEnrollment(id, reason));
    }

    @PutMapping("/{id}/refund")
    @PreAuthorize("hasRole('INTERNAL')")
    @Operation(summary = "Refund enrollment upon payment refund (Internal Feign endpoint)")
    public ResponseEntity<Void> refundEnrollment(@PathVariable("id") Long id) {
        enrollmentService.refundEnrollment(id);
        return ResponseEntity.noContent().build();
    }

    @GetMapping("/count")
    @PreAuthorize("hasRole('INTERNAL')")
    @Operation(summary = "Count active enrollments for a course (Internal check for course deletion)")
    public ResponseEntity<Map<String, Object>> countActiveEnrollments(@RequestParam Long courseId) {
        return ResponseEntity.ok(enrollmentService.countActiveEnrollments(courseId));
    }

    @GetMapping("/stats")
    @PreAuthorize("hasRole('ADMIN')")
    @SecurityRequirement(name = "bearerAuth")
    @Operation(summary = "Get enrollment counts and statistics (ADMIN only)")
    public ResponseEntity<Map<String, Object>> getStats(
            @RequestHeader(value = "X-User-Role", required = false) String role) {
        if (!"ADMIN".equalsIgnoreCase(role)) {
            throw new ForbiddenException("Only administrators can view enrollment statistics");
        }
        return ResponseEntity.ok(enrollmentService.getEnrollmentStats());
    }

    @GetMapping("/admin/report")
    @PreAuthorize("hasRole('ADMIN')")
    @SecurityRequirement(name = "bearerAuth")
    @Operation(summary = "Search and page enriched enrollment report rows (ADMIN only)")
    public ResponseEntity<PageResponse<EnrollmentReportRow>> getAdminReport(
            @RequestParam(required = false) Long courseId,
            @RequestParam(required = false) EnrollmentStatus status,
            @RequestParam(required = false) String search,
            @RequestParam(required = false) Long studentId,
            @RequestParam(defaultValue = "0") @Min(0) int page,
            @RequestParam(defaultValue = "10") @Min(1) @Max(100) int size,
            @RequestParam(defaultValue = "enrolledAt,desc") String sort) {
        return ResponseEntity.ok(PageResponse.from(enrollmentService.getAdminReport(
                courseId, status, search, studentId,
                PageRequest.of(page, size, parseReportSort(sort)))));
    }

    @GetMapping("/admin/summary")
    @PreAuthorize("hasRole('ADMIN')")
    @SecurityRequirement(name = "bearerAuth")
    @Operation(summary = "Enrollment and revenue report summary (ADMIN only)")
    public ResponseEntity<Map<String, Object>> getAdminSummary() {
        return ResponseEntity.ok(enrollmentService.getAdminSummary());
    }

    private Sort parseReportSort(String sort) {
        String[] parts = sort.split(",", 2);
        Set<String> allowed = Set.of("id", "enrolledAt", "status", "courseId", "studentId", "startDate", "endDate");
        String property = allowed.contains(parts[0]) ? parts[0] : "enrolledAt";
        Sort.Direction direction = parts.length > 1 && "asc".equalsIgnoreCase(parts[1])
                ? Sort.Direction.ASC : Sort.Direction.DESC;
        return Sort.by(direction, property);
    }
}
