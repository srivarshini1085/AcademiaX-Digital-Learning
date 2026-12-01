package com.academiax.course.dto;

import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.Size;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Positive;
import lombok.Data;

import java.math.BigDecimal;
import java.time.LocalDateTime;

@Data
public class CoursePatchRequest {
    @Size(min = 2, max = 20, message = "Course code must be between 2 and 20 characters")
    @Pattern(regexp = ".*\\S.*", message = "Course code cannot be blank")
    private String code;

    @Size(min = 3, max = 255, message = "Course title must be between 3 and 255 characters")
    @Pattern(regexp = ".*\\S.*", message = "Course title cannot be blank")
    private String title;

    @Size(max = 5000, message = "Description must not exceed 5000 characters")
    private String description;

    @Pattern(regexp = ".*\\S.*", message = "Department cannot be blank")
    private String department;

    @Positive(message = "Category ID must be positive")
    private Long categoryId;

    @Pattern(regexp = ".*\\S.*", message = "Level cannot be blank")
    private String level;

    @Min(value = 1, message = "Credits must be at least 1")
    @Max(value = 12, message = "Credits cannot exceed 12")
    private Integer credits;

    @Min(value = 1, message = "Course duration must be at least 1 month")
    @Max(value = 24, message = "Course duration cannot exceed 24 months")
    private Integer durationMonths;

    @Min(value = 1, message = "Total seats must be at least 1")
    private Integer totalSeats;

    @DecimalMin(value = "0.0", inclusive = true, message = "Tuition fee cannot be negative")
    private BigDecimal tuitionFee;

    @Pattern(regexp = ".*\\S.*", message = "Semester cannot be blank")
    private String semester;

    @Pattern(regexp = ".*\\S.*", message = "Academic year cannot be blank")
    private String academicYear;
    private LocalDateTime enrollmentDeadline;
}
