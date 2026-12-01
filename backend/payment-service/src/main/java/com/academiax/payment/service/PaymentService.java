package com.academiax.payment.service;

import com.academiax.payment.client.EnrollmentClient;
import com.academiax.payment.dto.PaymentRequest;
import com.academiax.payment.dto.PaymentResponse;
import com.academiax.payment.dto.RefundResponse;
import com.academiax.payment.dto.UpiInitiateResponse;
import com.academiax.payment.entity.IdempotencyRecord;
import com.academiax.payment.entity.Payment;
import com.academiax.payment.entity.PaymentMethod;
import com.academiax.payment.entity.PaymentStatus;
import com.academiax.payment.entity.Refund;
import com.academiax.payment.exception.*;
import com.academiax.payment.repository.IdempotencyRecordRepository;
import com.academiax.payment.repository.PaymentRepository;
import com.academiax.payment.repository.RefundRepository;
import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import feign.FeignException;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.annotation.Isolation;

import java.math.BigDecimal;
import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.time.LocalDateTime;
import java.util.*;

@Service
@RequiredArgsConstructor
@Slf4j
@Transactional(readOnly = true)
public class PaymentService {

    private final PaymentRepository paymentRepository;
    private final RefundRepository refundRepository;
    private final IdempotencyRecordRepository idempotencyRecordRepository;
    private final EnrollmentClient enrollmentClient;
    private final ObjectMapper objectMapper;

    @Value("${upi.payee-vpa}")
    private String upiPayeeVpa;

    @Value("${upi.payee-name}")
    private String upiPayeeName;

    @Transactional(isolation = Isolation.SERIALIZABLE)
    public PaymentResponse processPayment(PaymentRequest request, String idempotencyKey, Long authenticatedUserId, String userRole) {
        // Idempotency check: if key provided and already processed, return cached response
        if (idempotencyKey != null && !idempotencyKey.isBlank()) {
            Optional<IdempotencyRecord> recordOpt = idempotencyRecordRepository.findByIdempotencyKey(idempotencyKey.trim());
            if (recordOpt.isPresent()) {
                try {
                    log.info("Idempotency hit for key: {}", idempotencyKey);
                    return objectMapper.readValue(recordOpt.get().getResponseJson(), PaymentResponse.class);
                } catch (JsonProcessingException e) {
                    log.error("Failed to deserialize idempotency record", e);
                }
            }
        }

        // Load the enrollment as the caller, so enrollment-service enforces ownership (403 for someone else's).
        Map<String, Object> enrollment = fetchEnrollment(request.getEnrollmentId(), authenticatedUserId, userRole);
        if (!"SEAT_HELD".equals(String.valueOf(enrollment.get("status")))) {
            throw new ConflictException("Enrollment is not awaiting payment (status: " + enrollment.get("status") + ")");
        }
        Long studentId = ((Number) enrollment.get("studentId")).longValue();

        // Tuition is always the amount stored on the enrollment, never a client-supplied figure.
        BigDecimal amount = new BigDecimal(String.valueOf(enrollment.get("tuitionFee")));

        String rawCardNumber = request.getCardNumber() != null ? request.getCardNumber().replaceAll("\\s+", "") : "";
        String cardLast4 = rawCardNumber.length() >= 4 ? rawCardNumber.substring(rawCardNumber.length() - 4) : "0000";

        // Simulated card rule: card ending with "0002" or "4000000000000002" always fails for demo
        boolean isSimulatedFailureCard = rawCardNumber.endsWith("0002") || rawCardNumber.contains("4000000000000002");

        Payment payment = Payment.builder()
                .enrollmentId(request.getEnrollmentId())
                .studentId(studentId)
                .amount(amount)
                .transactionRef("TXN-" + UUID.randomUUID().toString().substring(0, 8).toUpperCase())
                .cardLast4(cardLast4)
                .paymentMethod(PaymentMethod.CARD)
                .createdAt(LocalDateTime.now())
                .build();

        Payment saved;
        PaymentResponse response;

        if (isSimulatedFailureCard) {
            payment.setStatus(PaymentStatus.FAILED);
            payment.setFailureReason("Transaction declined: Simulated test failure card (4000...0002) used");
            saved = paymentRepository.save(payment);

            // Inform enrollment service about payment failure to release seat
            try {
                enrollmentClient.failEnrollment(request.getEnrollmentId(), payment.getFailureReason());
            } catch (DownstreamServiceUnavailableException ex) {
                throw ex;
            } catch (Exception ex) {
                log.warn("Failed to notify enrollment service of payment failure: {}", ex.getMessage());
            }

            response = toResponse(saved);
        } else {
            payment.setStatus(PaymentStatus.SUCCESS);
            payment.setPaidAt(LocalDateTime.now());
            saved = paymentRepository.save(payment);

            // Inform enrollment service about payment success to confirm enrollment.
            // If it can't confirm (e.g. the hold expired a moment ago), reverse the charge instead of keeping the money.
            try {
                enrollmentClient.confirmEnrollment(request.getEnrollmentId(), saved.getId());
            } catch (DownstreamServiceUnavailableException ex) {
                throw ex;
            } catch (Exception ex) {
                log.warn("Enrollment {} could not be confirmed, auto-refunding payment {}: {}",
                        request.getEnrollmentId(), saved.getId(), ex.getMessage());
                saved.setStatus(PaymentStatus.REFUNDED);
                saved.setFailureReason("Auto-refunded: enrollment could not be confirmed (hold may have expired)");
                saved = paymentRepository.save(saved);
                recordRefund(saved, saved.getFailureReason());
            }

            response = toResponse(saved);
        }

        // Save idempotency record if key was provided
        if (idempotencyKey != null && !idempotencyKey.isBlank()) {
            try {
                IdempotencyRecord record = IdempotencyRecord.builder()
                        .idempotencyKey(idempotencyKey.trim())
                        .responseJson(objectMapper.writeValueAsString(response))
                        .createdAt(LocalDateTime.now())
                        .build();
                idempotencyRecordRepository.save(record);
            } catch (Exception ex) {
                log.warn("Could not save idempotency record: {}", ex.getMessage());
            }
        }

        return response;
    }

    @Transactional(isolation = Isolation.SERIALIZABLE)
    public UpiInitiateResponse initiateUpi(Long enrollmentId, Long authenticatedUserId, String userRole) {
        Map<String, Object> enrollment = fetchEnrollment(enrollmentId, authenticatedUserId, userRole);
        if (!"SEAT_HELD".equals(String.valueOf(enrollment.get("status")))) {
            throw new ConflictException("Enrollment is not awaiting payment (status: " + enrollment.get("status") + ")");
        }
        Object tuition = enrollment.get("tuitionFee");
        if (tuition == null) {
            throw new IllegalStateException("Enrollment does not have a stored tuition amount");
        }
        BigDecimal amount = new BigDecimal(String.valueOf(tuition));
        LocalDateTime expiresAt = LocalDateTime.now().plusMinutes(10);
        Payment payment = Payment.builder()
                .enrollmentId(enrollmentId)
                .studentId(((Number) enrollment.get("studentId")).longValue())
                .amount(amount)
                .status(PaymentStatus.PENDING)
                .paymentMethod(PaymentMethod.UPI)
                .transactionRef("UPI-" + UUID.randomUUID().toString().substring(0, 8).toUpperCase())
                .expiresAt(expiresAt)
                .createdAt(LocalDateTime.now())
                .build();
        Payment saved = paymentRepository.save(payment);
        String upiUri = "upi://pay?pa=" + upiPayeeVpa
                + "&pn=" + URLEncoder.encode(upiPayeeName, StandardCharsets.UTF_8)
                + "&am=" + amount.toPlainString()
                + "&cu=INR&tn=Enrollment-" + enrollmentId
                + "&tr=" + saved.getId();
        return new UpiInitiateResponse(saved.getId(), upiUri, amount, upiPayeeVpa, upiPayeeName, expiresAt);
    }

    @Transactional(isolation = Isolation.SERIALIZABLE)
    public PaymentResponse confirmUpi(Long paymentId, String utr, String idempotencyKey,
                                      Long authenticatedUserId, String userRole) {
        Payment payment = paymentRepository.findById(paymentId)
                .orElseThrow(() -> new ResourceNotFoundException("Payment not found with id: " + paymentId));
        if (authenticatedUserId == null || !authenticatedUserId.equals(payment.getStudentId())) {
            throw new ForbiddenException("You cannot confirm another student's payment");
        }
        if (!utr.matches("\\d{12}")) {
            throw new IllegalArgumentException("UTR must contain exactly 12 digits");
        }
        if (payment.getPaymentMethod() != PaymentMethod.UPI) {
            throw new ConflictException("Payment is not a UPI transaction");
        }
        if (idempotencyKey != null && !idempotencyKey.isBlank()) {
            Optional<IdempotencyRecord> record = idempotencyRecordRepository.findByIdempotencyKey(idempotencyKey.trim());
            if (record.isPresent()) {
                try {
                    PaymentResponse cached = objectMapper.readValue(record.get().getResponseJson(), PaymentResponse.class);
                    if (paymentId.equals(cached.getId())) return cached;
                    throw new ConflictException("Idempotency-Key was already used for a different payment");
                } catch (JsonProcessingException ex) {
                    log.error("Failed to deserialize UPI idempotency record", ex);
                }
            }
        }

        if (payment.getStatus() == PaymentStatus.SUCCESS && utr.equals(payment.getUtr())) {
            return toResponse(payment);
        }
        if (payment.getStatus() != PaymentStatus.PENDING) {
            throw new ConflictException("Payment is not awaiting UPI confirmation");
        }
        if (payment.getExpiresAt() == null || !payment.getExpiresAt().isAfter(LocalDateTime.now())) {
            throw new DeadlinePassedException("UPI payment request has expired");
        }
        if (paymentRepository.existsByUtr(utr)) {
            throw new ConflictException("This UTR has already been used");
        }

        payment.setUtr(utr);
        payment.setStatus(PaymentStatus.SUCCESS);
        payment.setPaidAt(LocalDateTime.now());
        Payment saved = paymentRepository.saveAndFlush(payment);
        try {
            enrollmentClient.confirmEnrollment(saved.getEnrollmentId(), saved.getId());
        } catch (DownstreamServiceUnavailableException ex) {
            throw ex;
        } catch (Exception ex) {
            log.warn("Enrollment {} could not be confirmed, auto-refunding UPI payment {}: {}",
                    saved.getEnrollmentId(), saved.getId(), ex.getMessage());
            saved.setStatus(PaymentStatus.REFUNDED);
            saved.setFailureReason("Auto-refunded: enrollment could not be confirmed (hold may have expired)");
            saved = paymentRepository.save(saved);
            recordRefund(saved, saved.getFailureReason());
        }

        PaymentResponse response = toResponse(saved);
        if (idempotencyKey != null && !idempotencyKey.isBlank()) {
            try {
                idempotencyRecordRepository.save(IdempotencyRecord.builder()
                        .idempotencyKey(idempotencyKey.trim())
                        .responseJson(objectMapper.writeValueAsString(response))
                        .createdAt(LocalDateTime.now())
                        .build());
            } catch (Exception ex) {
                log.warn("Could not save UPI idempotency record: {}", ex.getMessage());
            }
        }
        return response;
    }

    @Transactional(isolation = Isolation.SERIALIZABLE)
    public PaymentResponse confirmPayment(Long paymentId) {
        Payment payment = paymentRepository.findById(paymentId)
                .orElseThrow(() -> new ResourceNotFoundException("Payment not found with id: " + paymentId));

        payment.setStatus(PaymentStatus.SUCCESS);
        payment.setPaidAt(LocalDateTime.now());
        return toResponse(paymentRepository.save(payment));
    }

    @Transactional(isolation = Isolation.SERIALIZABLE)
    public PaymentResponse failPayment(Long paymentId) {
        Payment payment = paymentRepository.findById(paymentId)
                .orElseThrow(() -> new ResourceNotFoundException("Payment not found with id: " + paymentId));

        payment.setStatus(PaymentStatus.FAILED);
        payment.setFailureReason("Manual failure update");
        return toResponse(paymentRepository.save(payment));
    }

    @Transactional(isolation = Isolation.SERIALIZABLE)
    public PaymentResponse refundPayment(Long paymentId, Long authenticatedUserId, String userRole) {
        Payment payment = paymentRepository.findDetailsById(paymentId)
                .orElseThrow(() -> new ResourceNotFoundException("Payment not found with id: " + paymentId));

        if (payment.getStatus() != PaymentStatus.SUCCESS) {
            throw new ConflictException("Only successfully confirmed payments can be refunded. Current status: " + payment.getStatus());
        }

        payment.setStatus(PaymentStatus.REFUNDED);
        Payment saved = paymentRepository.save(payment);
        recordRefund(saved, "Customer requested refund");

        // Notify enrollment service to refund enrollment and release seat (auto-promote waitlist)
        try {
            enrollmentClient.refundEnrollment(payment.getEnrollmentId());
        } catch (DownstreamServiceUnavailableException ex) {
            throw ex;
        } catch (Exception ex) {
            log.warn("Failed to notify enrollment service of refund: {}", ex.getMessage());
        }

        return toResponse(saved);
    }

    @Transactional(readOnly = true)
    public List<PaymentResponse> getByStudentId(Long studentId, Long authenticatedUserId, String userRole) {
        return paymentRepository.findByStudentId(studentId).stream().map(this::toResponse).toList();
    }

    @Transactional(readOnly = true)
    public Page<PaymentResponse> searchPayments(PaymentStatus status, Long studentId, Pageable pageable) {
        return paymentRepository.searchPayments(status, studentId, pageable).map(this::toResponse);
    }

    @Transactional(readOnly = true)
    public List<PaymentResponse> getPaymentsByIds(List<Long> ids) {
        return paymentRepository.findByIdIn(ids.stream().distinct().limit(200).toList())
                .stream().map(this::toResponse).toList();
    }

    @Transactional(readOnly = true)
    public Map<String, Object> getAdminSummary() {
        Map<String, Object> revenueByMethod = new LinkedHashMap<>();
        paymentRepository.calculateRevenueByPaymentMethod().forEach(row ->
                revenueByMethod.put(String.valueOf(row[0]), row[1]));
        Map<String, Object> summary = new HashMap<>();
        BigDecimal revenue = paymentRepository.calculateTotalRevenue();
        summary.put("revenueTotal", revenue == null ? BigDecimal.ZERO : revenue);
        summary.put("revenueByPaymentMethod", revenueByMethod);
        return summary;
    }

    @Transactional(readOnly = true)
    public PaymentResponse getById(Long paymentId, Long authenticatedUserId, String userRole) {
        Payment payment = paymentRepository.findById(paymentId)
                .orElseThrow(() -> new ResourceNotFoundException("Payment not found with id: " + paymentId));

        return toResponse(payment);
    }

    @Transactional(readOnly = true)
    public Map<String, Object> getPaymentStats() {
        Map<String, Object> stats = new HashMap<>();
        BigDecimal totalRevenue = paymentRepository.calculateTotalRevenue();
        stats.put("totalRevenue", totalRevenue != null ? totalRevenue : BigDecimal.ZERO);
        stats.put("successfulPayments", paymentRepository.countByStatus(PaymentStatus.SUCCESS));
        stats.put("failedPayments", paymentRepository.countByStatus(PaymentStatus.FAILED));
        stats.put("refundedPayments", paymentRepository.countByStatus(PaymentStatus.REFUNDED));
        stats.put("totalTransactions", paymentRepository.count());
        return stats;
    }

    @Transactional(readOnly = true)
    public Page<RefundResponse> getRefunds(Long paymentId, Pageable pageable) {
        if (!paymentRepository.existsById(paymentId)) {
            throw new ResourceNotFoundException("Payment not found with id: " + paymentId);
        }
        return refundRepository.findByPaymentId(paymentId, pageable).map(refund ->
                new RefundResponse(refund.getId(), paymentId, refund.getAmount(), refund.getReason(),
                        refund.getRefundReference(), refund.getCreatedAt()));
    }

    private void recordRefund(Payment payment, String reason) {
        refundRepository.save(Refund.builder()
                .payment(payment)
                .amount(payment.getAmount())
                .reason(reason)
                .refundReference("RFD-" + UUID.randomUUID().toString().substring(0, 8).toUpperCase())
                .build());
    }

    private Map<String, Object> fetchEnrollment(Long enrollmentId, Long userId, String role) {
        try {
            return enrollmentClient.getEnrollment(enrollmentId, userId, role);
        } catch (FeignException.Forbidden ex) {
            throw new ForbiddenException("You cannot pay for another student's enrollment");
        } catch (FeignException.NotFound ex) {
            throw new ResourceNotFoundException("Enrollment not found with id: " + enrollmentId);
        }
    }

    private PaymentResponse toResponse(Payment payment) {
        return PaymentResponse.builder()
                .id(payment.getId())
                .enrollmentId(payment.getEnrollmentId())
                .studentId(payment.getStudentId())
                .amount(payment.getAmount())
                .status(payment.getStatus())
                .paymentMethod(payment.getPaymentMethod())
                .transactionRef(payment.getTransactionRef())
                .failureReason(payment.getFailureReason())
                .cardLast4(payment.getCardLast4())
                .utr(payment.getUtr())
                .paidAt(payment.getPaidAt())
                .createdAt(payment.getCreatedAt())
                .expiresAt(payment.getExpiresAt())
                .build();
    }
}
