package com.academiax.enrollment.security;

import com.academiax.enrollment.client.CourseClient;
import com.academiax.enrollment.entity.Enrollment;
import com.academiax.enrollment.repository.EnrollmentRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.security.core.Authentication;
import org.springframework.stereotype.Component;

import java.util.Map;

@Component("ownership")
@RequiredArgsConstructor
public class OwnershipAuthorization {

    private final EnrollmentRepository enrollmentRepository;
    private final CourseClient courseClient;

    public boolean isCurrentUser(Long userId, Authentication authentication) {
        Long currentId = userId(authentication);
        return currentId != null && currentId.equals(userId);
    }

    public boolean ownsEnrollment(Long enrollmentId, Authentication authentication) {
        Long userId = userId(authentication);
        if (userId == null) {
            return false;
        }
        return enrollmentRepository.findById(enrollmentId)
                .map(Enrollment::getStudentId)
                .map(userId::equals)
                .orElse(true);
    }

    public boolean managesCourse(Long courseId, Authentication authentication) {
        Long userId = userId(authentication);
        if (userId == null) {
            return false;
        }
        Map<String, Object> course = courseClient.getCourse(courseId);
        return course != null && course.get("instructorId") instanceof Number instructorId
                && instructorId.longValue() == userId;
    }

    private Long userId(Authentication authentication) {
        if (authentication == null || !(authentication.getPrincipal() instanceof AuthenticatedUser user)) {
            return null;
        }
        return user.id();
    }
}
