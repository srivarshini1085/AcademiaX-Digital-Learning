package com.academiax.payment.client;

import io.github.resilience4j.retry.annotation.Retry;
import org.springframework.cloud.openfeign.FeignClient;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestParam;

import java.util.Map;

@FeignClient(name = "ENROLLMENT-SERVICE", fallbackFactory = EnrollmentClientFallbackFactory.class)
public interface EnrollmentClient {

    @Retry(name = "ENROLLMENTSERVICE")
    @GetMapping("/enrollments/{id}")
    Map<String, Object> getEnrollment(@PathVariable("id") Long id,
                                      @RequestHeader("X-User-Id") Long userId,
                                      @RequestHeader("X-User-Role") String role);

    @Retry(name = "ENROLLMENTSERVICE")
    @PutMapping("/enrollments/{id}/confirm")
    Map<String, Object> confirmEnrollment(@PathVariable("id") Long id, @RequestParam("paymentId") Long paymentId);

    @Retry(name = "ENROLLMENTSERVICE")
    @PutMapping("/enrollments/{id}/fail")
    Map<String, Object> failEnrollment(@PathVariable("id") Long id, @RequestParam("reason") String reason);

    @Retry(name = "ENROLLMENTSERVICE")
    @PutMapping("/enrollments/{id}/refund")
    Map<String, Object> refundEnrollment(@PathVariable("id") Long id);
}
