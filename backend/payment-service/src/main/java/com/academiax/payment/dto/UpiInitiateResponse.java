package com.academiax.payment.dto;

import java.math.BigDecimal;
import java.time.LocalDateTime;

public record UpiInitiateResponse(
        Long paymentId,
        String upiUri,
        BigDecimal amount,
        String payeeVpa,
        String payeeName,
        LocalDateTime expiresAt) {
}
