package com.academiax.enrollment.client;

import com.academiax.enrollment.exception.*;
import feign.FeignException;
import org.springframework.cloud.openfeign.FallbackFactory;
import org.springframework.stereotype.Component;

import java.util.Map;
import java.util.List;

@Component
public class CourseClientFallbackFactory implements FallbackFactory<CourseClient> {

    @Override
    public CourseClient create(Throwable cause) {
        return new CourseClient() {
            @Override
            public Map<String, Object> getCourse(Long id) {
                throw failure(cause);
            }

            @Override
            public List<Map<String, Object>> getCoursesByIds(List<Long> ids) {
                throw failure(cause);
            }

            @Override
            public Map<String, Object> searchByCode(String courseCode) {
                throw failure(cause);
            }

            @Override
            public Map<String, Object> reserveSeat(Long id) {
                throw failure(cause);
            }

            @Override
            public Map<String, Object> releaseSeat(Long id) {
                throw failure(cause);
            }
        };
    }

    private RuntimeException failure(Throwable cause) {
        Throwable original = unwrap(cause);
        if (original instanceof CourseFullException || original instanceof DuplicateEnrollmentException
                || original instanceof DeadlinePassedException || original instanceof InvalidStateTransitionException
                || original instanceof ResourceNotFoundException || original instanceof ForbiddenException
                || original instanceof ConflictException || original instanceof IllegalArgumentException) {
            return (RuntimeException) original;
        }
        if (original instanceof FeignException feign && feign.status() == 422) {
            return new DeadlinePassedException(feign.getMessage());
        }
        return new DownstreamServiceUnavailableException("Course service", cause);
    }

    private Throwable unwrap(Throwable cause) {
        Throwable original = cause;
        while (original.getCause() != null && original.getCause() != original) {
            original = original.getCause();
        }
        return original;
    }
}
