package com.academiax.enrollment.client;

import com.academiax.enrollment.exception.*;
import feign.FeignException;
import org.springframework.cloud.openfeign.FallbackFactory;
import org.springframework.stereotype.Component;

import java.util.Map;
import java.util.List;

@Component
public class PaymentClientFallbackFactory implements FallbackFactory<PaymentClient> {

    @Override
    public PaymentClient create(Throwable cause) {
        return new PaymentClient() {
            @Override
            public Map<String, Object> createPayment(Map<String, Object> request, String idempotencyKey, Long userId, String role) {
                throw failure(cause);
            }

            @Override
            public Map<String, Object> confirmPayment(Long id) {
                throw failure(cause);
            }

            @Override
            public Map<String, Object> refundPayment(Long id) {
                throw failure(cause);
            }

            @Override
            public List<Map<String, Object>> getPaymentsByIds(List<Long> ids) {
                throw failure(cause);
            }

            @Override
            public Map<String, Object> getAdminSummary() {
                throw failure(cause);
            }
        };
    }

    private RuntimeException failure(Throwable cause) {
        Throwable original = cause;
        while (original.getCause() != null && original.getCause() != original) {
            original = original.getCause();
        }
        if (original instanceof ConflictException || original instanceof ForbiddenException
                || original instanceof ResourceNotFoundException || original instanceof IllegalArgumentException) {
            return (RuntimeException) original;
        }
        if (original instanceof FeignException feign && feign.status() == 422) {
            return new DeadlinePassedException(feign.getMessage());
        }
        return new DownstreamServiceUnavailableException("Payment service", cause);
    }
}
