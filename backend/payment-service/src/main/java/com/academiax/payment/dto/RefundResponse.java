package com.academiax.payment.dto;

import java.math.BigDecimal;
import java.time.LocalDateTime;

public record RefundResponse(Long id, Long paymentId, BigDecimal amount, String reason,
                             String refundReference, LocalDateTime createdAt) {
}
