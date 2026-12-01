package com.academiax.course.security;

import com.academiax.course.entity.Course;
import com.academiax.course.repository.CourseRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.security.core.Authentication;
import org.springframework.stereotype.Component;

@Component("ownership")
@RequiredArgsConstructor
public class OwnershipAuthorization {

    private final CourseRepository courseRepository;

    public boolean isCourseInstructor(Long courseId, Authentication authentication) {
        Long userId = userId(authentication);
        if (userId == null) {
            return false;
        }
        return courseRepository.findByIdAndDeletedFalse(courseId)
                .map(Course::getInstructorId)
                .map(userId::equals)
                .orElse(true);
    }

    private Long userId(Authentication authentication) {
        if (authentication == null || !(authentication.getPrincipal() instanceof AuthenticatedUser user)) {
            return null;
        }
        return user.id();
    }
}
