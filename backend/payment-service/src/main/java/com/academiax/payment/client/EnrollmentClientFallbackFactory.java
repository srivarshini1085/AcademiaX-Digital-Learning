package com.academiax.payment.client;

import com.academiax.payment.exception.*;
import feign.FeignException;
import org.springframework.cloud.openfeign.FallbackFactory;
import org.springframework.stereotype.Component;

import java.util.Map;

@Component
public class EnrollmentClientFallbackFactory implements FallbackFactory<EnrollmentClient> {

    @Override
    public EnrollmentClient create(Throwable cause) {
        return new EnrollmentClient() {
            @Override
            public Map<String, Object> getEnrollment(Long id, Long userId, String role) {
                throw failure(cause);
            }

            @Override
            public Map<String, Object> confirmEnrollment(Long id, Long paymentId) {
                throw failure(cause);
            }

            @Override
            public Map<String, Object> failEnrollment(Long id, String reason) {
                throw failure(cause);
            }

            @Override
            public Map<String, Object> refundEnrollment(Long id) {
                throw failure(cause);
            }
        };
    }

    private RuntimeException failure(Throwable cause) {
        Throwable original = cause;
        while (original.getCause() != null && original.getCause() != original) {
            original = original.getCause();
        }
        if (original instanceof ConflictException || original instanceof DeadlinePassedException
                || original instanceof ForbiddenException || original instanceof ResourceNotFoundException
                || original instanceof IllegalArgumentException) {
            return (RuntimeException) original;
        }
        if (original instanceof FeignException feign && feign.status() == 422) {
            return new DeadlinePassedException(feign.getMessage());
        }
        return new DownstreamServiceUnavailableException("Enrollment service", cause);
    }
}
