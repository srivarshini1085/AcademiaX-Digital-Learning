package com.academiax.course.client;

import com.academiax.course.exception.ConflictException;
import com.academiax.course.exception.DeadlinePassedException;
import com.academiax.course.exception.DownstreamServiceUnavailableException;
import com.academiax.course.exception.ForbiddenException;
import com.academiax.course.exception.ResourceNotFoundException;
import feign.FeignException;
import org.springframework.cloud.openfeign.FallbackFactory;
import org.springframework.stereotype.Component;

@Component
public class EnrollmentClientFallbackFactory implements FallbackFactory<EnrollmentClient> {

    @Override
    public EnrollmentClient create(Throwable cause) {
        return courseId -> {
            throw failure(cause);
        };
    }

    private RuntimeException failure(Throwable cause) {
        Throwable original = cause;
        while (original.getCause() != null && original.getCause() != original) {
            original = original.getCause();
        }
        if (original instanceof ConflictException conflict) return conflict;
        if (original instanceof DeadlinePassedException deadline) return deadline;
        if (original instanceof ForbiddenException forbidden) return forbidden;
        if (original instanceof ResourceNotFoundException notFound) return notFound;
        if (original instanceof IllegalArgumentException badRequest) return badRequest;
        if (original instanceof FeignException feign && (feign.status() == 409 || feign.status() == 422)) {
            return new ConflictException(feign.getMessage());
        }
        return new DownstreamServiceUnavailableException("Enrollment service", cause);
    }
}
