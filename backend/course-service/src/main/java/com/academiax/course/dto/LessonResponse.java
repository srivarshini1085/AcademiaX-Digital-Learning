package com.academiax.course.dto;

import java.time.LocalDateTime;

public record LessonResponse(Long id, Long moduleId, String title, String content, Integer position,
                             Integer durationMinutes, LocalDateTime createdAt, LocalDateTime updatedAt) {
}
