package com.academiax.payment.controller;

import com.academiax.payment.dto.PaymentRequest;
import com.academiax.payment.dto.PaymentResponse;
import com.academiax.payment.dto.RefundResponse;
import com.academiax.payment.dto.PageResponse;
import com.academiax.payment.dto.UpiConfirmRequest;
import com.academiax.payment.dto.UpiInitiateRequest;
import com.academiax.payment.dto.UpiInitiateResponse;
import com.academiax.payment.entity.PaymentStatus;
import com.academiax.payment.exception.ForbiddenException;
import com.academiax.payment.exception.UnauthorizedException;
import com.academiax.payment.service.PaymentService;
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

@RestController
@RequestMapping("/payments")
@RequiredArgsConstructor
@Validated
@Tag(name = "Payments", description = "Tuition processing, simulated transactions, idempotency, and refunds")
public class PaymentController {

    private final PaymentService paymentService;

    @PostMapping
    @PreAuthorize("hasRole('STUDENT')")
    @SecurityRequirement(name = "bearerAuth")
    @Operation(summary = "Process tuition payment with Idempotency-Key support and test failure simulation")
    public ResponseEntity<PaymentResponse> createPayment(
            @Valid @RequestBody PaymentRequest request,
            @RequestHeader(value = "Idempotency-Key", required = false) String idempotencyKey,
            @RequestHeader(value = "X-User-Id", required = false) Long userId,
            @RequestHeader(value = "X-User-Role", required = false) String role) {
        PaymentResponse response = paymentService.processPayment(request, idempotencyKey, userId, role);
        return ResponseEntity.created(ServletUriComponentsBuilder.fromCurrentRequest()
                .path("/{id}").buildAndExpand(response.getId()).toUri()).body(response);
    }

    @PostMapping("/upi/initiate")
    @PreAuthorize("hasRole('STUDENT')")
    @SecurityRequirement(name = "bearerAuth")
    @Operation(summary = "Create a demo UPI payment request for a held enrollment")
    public ResponseEntity<UpiInitiateResponse> initiateUpi(
            @Valid @RequestBody UpiInitiateRequest request,
            @RequestHeader(value = "X-User-Id", required = false) Long userId,
            @RequestHeader(value = "X-User-Role", required = false) String role) {
        return ResponseEntity.ok(paymentService.initiateUpi(request.getEnrollmentId(), userId, role));
    }

    @PostMapping("/upi/{paymentId}/confirm")
    @PreAuthorize("hasRole('STUDENT') and @ownership.ownsPayment(#p0, authentication)")
    @SecurityRequirement(name = "bearerAuth")
    @Operation(summary = "Confirm a demo UPI payment using the student's 12-digit UTR (not bank-verified)")
    public ResponseEntity<PaymentResponse> confirmUpi(
            @PathVariable Long paymentId,
            @Valid @RequestBody UpiConfirmRequest request,
            @RequestHeader(value = "Idempotency-Key", required = false) String idempotencyKey,
            @RequestHeader(value = "X-User-Id", required = false) Long userId,
            @RequestHeader(value = "X-User-Role", required = false) String role) {
        return ResponseEntity.ok(paymentService.confirmUpi(paymentId, request.getUtr(),
                idempotencyKey, userId, role));
    }

    @GetMapping("/batch")
    @PreAuthorize("hasAnyRole('ADMIN', 'INTERNAL')")
    @Operation(summary = "Batch lookup of payments for administrative reports")
    public ResponseEntity<List<PaymentResponse>> getPaymentsByIds(@RequestParam List<Long> ids) {
        return ResponseEntity.ok(paymentService.getPaymentsByIds(ids));
    }

    @GetMapping("/admin/summary")
    @PreAuthorize("hasAnyRole('ADMIN', 'INTERNAL')")
    @Operation(summary = "Revenue totals grouped by payment method for admin enrollment reports")
    public ResponseEntity<Map<String, Object>> getAdminSummary() {
        return ResponseEntity.ok(paymentService.getAdminSummary());
    }

    @PostMapping("/{id}/confirm")
    @PreAuthorize("hasRole('INTERNAL')")
    @Operation(summary = "Confirm payment (Internal Feign call with explicit @PathVariable)")
    public ResponseEntity<PaymentResponse> confirmPayment(@PathVariable("id") Long id) {
        return ResponseEntity.ok(paymentService.confirmPayment(id));
    }

    @PostMapping("/{id}/fail")
    @PreAuthorize("hasRole('INTERNAL')")
    @Operation(summary = "Mark payment failed")
    public ResponseEntity<PaymentResponse> failPayment(@PathVariable("id") Long id) {
        return ResponseEntity.ok(paymentService.failPayment(id));
    }

    @PostMapping("/{id}/refund")
    @PreAuthorize("hasRole('ADMIN') or @ownership.ownsPayment(#id, authentication)")
    @SecurityRequirement(name = "bearerAuth")
    @Operation(summary = "Refund a confirmed payment and trigger compensating saga transaction")
    public ResponseEntity<PaymentResponse> refundPayment(
            @PathVariable("id") Long id,
            @RequestHeader(value = "X-User-Id", required = false) Long userId,
            @RequestHeader(value = "X-User-Role", required = false) String role) {
        return ResponseEntity.ok(paymentService.refundPayment(id, userId, role));
    }

    @GetMapping
    @PreAuthorize("hasRole('ADMIN')")
    @SecurityRequirement(name = "bearerAuth")
    @Operation(summary = "List all payments with filters and pagination (ADMIN only)")
    public ResponseEntity<PageResponse<PaymentResponse>> getAllPayments(
            @RequestParam(required = false) PaymentStatus status,
            @RequestParam(required = false) Long studentId,
            @RequestParam(defaultValue = "0") @Min(0) int page,
            @RequestParam(defaultValue = "10") @Min(1) @Max(100) int size,
            @RequestHeader(value = "X-User-Role", required = false) String role) {
        if (!"ADMIN".equalsIgnoreCase(role)) {
            throw new ForbiddenException("Only administrators can view all payment records");
        }
        PageRequest pageRequest = PageRequest.of(page, size, Sort.by(Sort.Direction.DESC, "id"));
        return ResponseEntity.ok(PageResponse.from(paymentService.searchPayments(status, studentId, pageRequest)));
    }

    @GetMapping("/my")
    @PreAuthorize("hasRole('STUDENT')")
    @SecurityRequirement(name = "bearerAuth")
    @Operation(summary = "Get payment history for the logged-in student")
    public ResponseEntity<List<PaymentResponse>> getMyPayments(
            @RequestHeader(value = "X-User-Id", required = false) Long userId,
            @RequestHeader(value = "X-User-Role", required = false) String role) {
        if (userId == null) {
            throw new UnauthorizedException("Authentication required");
        }
        return ResponseEntity.ok(paymentService.getByStudentId(userId, userId, role));
    }

    @GetMapping("/student/{studentId}")
    @PreAuthorize("hasRole('ADMIN') or @ownership.isCurrentUser(#studentId, authentication)")
    @SecurityRequirement(name = "bearerAuth")
    @Operation(summary = "Get payments for a specific student (Student himself or ADMIN)")
    public ResponseEntity<List<PaymentResponse>> getStudentPayments(
            @PathVariable("studentId") Long studentId,
            @RequestHeader(value = "X-User-Id", required = false) Long userId,
            @RequestHeader(value = "X-User-Role", required = false) String role) {
        return ResponseEntity.ok(paymentService.getByStudentId(studentId, userId, role));
    }

    @GetMapping("/{id}")
    @PreAuthorize("hasRole('ADMIN') or @ownership.ownsPayment(#id, authentication)")
    @SecurityRequirement(name = "bearerAuth")
    @Operation(summary = "Get payment details by ID")
    public ResponseEntity<PaymentResponse> getById(
            @PathVariable("id") Long id,
            @RequestHeader(value = "X-User-Id", required = false) Long userId,
            @RequestHeader(value = "X-User-Role", required = false) String role) {
        return ResponseEntity.ok(paymentService.getById(id, userId, role));
    }

    @GetMapping("/{id}/refunds")
    @PreAuthorize("hasRole('ADMIN') or @ownership.ownsPayment(#id, authentication)")
    @SecurityRequirement(name = "bearerAuth")
    @Operation(summary = "List refunds for a payment")
    public ResponseEntity<PageResponse<RefundResponse>> getRefunds(
            @PathVariable("id") Long id,
            @RequestParam(defaultValue = "0") @Min(0) int page,
            @RequestParam(defaultValue = "20") @Min(1) @Max(100) int size) {
        return ResponseEntity.ok(PageResponse.from(paymentService.getRefunds(id,
                PageRequest.of(page, size, Sort.by(Sort.Direction.ASC, "createdAt")))));
    }

    @GetMapping("/stats")
    @PreAuthorize("hasRole('ADMIN')")
    @SecurityRequirement(name = "bearerAuth")
    @Operation(summary = "Get payment statistics, revenue total, and counts by status (ADMIN only)")
    public ResponseEntity<Map<String, Object>> getStats(
            @RequestHeader(value = "X-User-Role", required = false) String role) {
        if (!"ADMIN".equalsIgnoreCase(role)) {
            throw new ForbiddenException("Only administrators can view financial metrics");
        }
        return ResponseEntity.ok(paymentService.getPaymentStats());
    }
}
