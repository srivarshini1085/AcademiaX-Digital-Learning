package com.academiax.enrollment.client;

import io.github.resilience4j.retry.annotation.Retry;
import org.springframework.cloud.openfeign.FeignClient;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestParam;

import java.util.Map;
import java.util.List;

@FeignClient(name = "PAYMENT-SERVICE", fallbackFactory = PaymentClientFallbackFactory.class)
public interface PaymentClient {

    @Retry(name = "PAYMENTSERVICE")
    @PostMapping("/payments")
    Map<String, Object> createPayment(
            @RequestBody Map<String, Object> request,
            @RequestHeader(value = "Idempotency-Key", required = false) String idempotencyKey,
            @RequestHeader("X-User-Id") Long userId,
            @RequestHeader("X-User-Role") String role
    );

    @Retry(name = "PAYMENTSERVICE")
    @PostMapping("/payments/{id}/confirm")
    Map<String, Object> confirmPayment(@PathVariable("id") Long id);

    @Retry(name = "PAYMENTSERVICE")
    @PostMapping("/payments/{id}/refund")
    Map<String, Object> refundPayment(@PathVariable("id") Long id);

    @Retry(name = "PAYMENTSERVICE")
    @GetMapping("/payments/batch")
    List<Map<String, Object>> getPaymentsByIds(@RequestParam("ids") List<Long> ids);

    @Retry(name = "PAYMENTSERVICE")
    @GetMapping("/payments/admin/summary")
    Map<String, Object> getAdminSummary();
}
