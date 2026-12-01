package com.academiax.course.dto;

import java.time.LocalDateTime;
import java.util.List;

public record CourseModuleResponse(Long id, Long courseId, String title, String description, Integer position,
                                   LocalDateTime createdAt, LocalDateTime updatedAt,
                                   List<LessonResponse> lessons) {
}
