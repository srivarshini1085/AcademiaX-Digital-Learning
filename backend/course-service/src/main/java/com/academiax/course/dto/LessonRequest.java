package com.academiax.course.dto;

import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

public record LessonRequest(
        @NotBlank @Size(max = 255) String title,
        String content,
        @NotNull @Min(1) Integer position,
        @Min(1) Integer durationMinutes) {
}
