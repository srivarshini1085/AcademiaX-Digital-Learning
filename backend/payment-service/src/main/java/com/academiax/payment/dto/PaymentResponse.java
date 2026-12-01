package com.academiax.payment.dto;

import com.academiax.payment.entity.PaymentStatus;
import com.academiax.payment.entity.PaymentMethod;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.math.BigDecimal;
import java.time.LocalDateTime;

@Data
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class PaymentResponse {
    private Long id;
    private Long enrollmentId;
    private Long studentId;
    private BigDecimal amount;
    private PaymentStatus status;
    private PaymentMethod paymentMethod;
    private String transactionRef;
    private String failureReason;
    private String cardLast4;
    private String utr;
    private LocalDateTime paidAt;
    private LocalDateTime createdAt;
    private LocalDateTime expiresAt;
}
