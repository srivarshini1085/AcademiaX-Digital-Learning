package com.academiax.course.controller;

import com.academiax.course.dto.CourseModuleRequest;
import com.academiax.course.dto.CourseModuleResponse;
import com.academiax.course.dto.LessonRequest;
import com.academiax.course.dto.LessonResponse;
import com.academiax.course.dto.PageResponse;
import com.academiax.course.service.CourseContentService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.servlet.support.ServletUriComponentsBuilder;

@RestController
@RequestMapping("/courses/{courseId}/modules")
@RequiredArgsConstructor
@Validated
@Tag(name = "Course content", description = "Course modules and lessons")
public class CourseContentController {

    private final CourseContentService contentService;

    @GetMapping
    @Operation(summary = "Search and page course modules")
    public ResponseEntity<PageResponse<CourseModuleResponse>> listModules(
            @PathVariable Long courseId,
            @RequestParam(required = false) String keyword,
            @RequestParam(defaultValue = "0") @Min(0) int page,
            @RequestParam(defaultValue = "20") @Min(1) @Max(100) int size) {
        return ResponseEntity.ok(PageResponse.from(contentService.listModules(courseId, keyword,
                PageRequest.of(page, size, Sort.by(Sort.Direction.ASC, "position")))));
    }

    @PostMapping
    @PreAuthorize("hasRole('ADMIN') or @ownership.isCourseInstructor(#courseId, authentication)")
    @SecurityRequirement(name = "bearerAuth")
    @Operation(summary = "Create a course module")
    public ResponseEntity<CourseModuleResponse> createModule(
            @PathVariable Long courseId, @Valid @RequestBody CourseModuleRequest request) {
        CourseModuleResponse created = contentService.createModule(courseId, request);
        return ResponseEntity.created(ServletUriComponentsBuilder.fromCurrentRequest()
                .path("/{id}").buildAndExpand(created.id()).toUri()).body(created);
    }

    @GetMapping("/{moduleId}")
    @Operation(summary = "Get a module with its ordered lessons")
    public ResponseEntity<CourseModuleResponse> getModule(@PathVariable Long courseId,
                                                           @PathVariable Long moduleId) {
        return ResponseEntity.ok(contentService.getModule(courseId, moduleId));
    }

    @PutMapping("/{moduleId}")
    @PreAuthorize("hasRole('ADMIN') or @ownership.isCourseInstructor(#courseId, authentication)")
    @SecurityRequirement(name = "bearerAuth")
    @Operation(summary = "Update a course module")
    public ResponseEntity<CourseModuleResponse> updateModule(
            @PathVariable Long courseId, @PathVariable Long moduleId,
            @Valid @RequestBody CourseModuleRequest request) {
        return ResponseEntity.ok(contentService.updateModule(courseId, moduleId, request));
    }

    @DeleteMapping("/{moduleId}")
    @PreAuthorize("hasRole('ADMIN') or @ownership.isCourseInstructor(#courseId, authentication)")
    @SecurityRequirement(name = "bearerAuth")
    @Operation(summary = "Delete a course module and its lessons")
    public ResponseEntity<Void> deleteModule(@PathVariable Long courseId, @PathVariable Long moduleId) {
        contentService.deleteModule(courseId, moduleId);
        return ResponseEntity.noContent().build();
    }

    @GetMapping("/{moduleId}/lessons")
    @Operation(summary = "Search and page lessons in a module")
    public ResponseEntity<PageResponse<LessonResponse>> listLessons(
            @PathVariable Long courseId, @PathVariable Long moduleId,
            @RequestParam(required = false) String keyword,
            @RequestParam(defaultValue = "0") @Min(0) int page,
            @RequestParam(defaultValue = "20") @Min(1) @Max(100) int size) {
        return ResponseEntity.ok(PageResponse.from(contentService.listLessons(courseId, moduleId, keyword,
                PageRequest.of(page, size, Sort.by(Sort.Direction.ASC, "position")))));
    }

    @PostMapping("/{moduleId}/lessons")
    @PreAuthorize("hasRole('ADMIN') or @ownership.isCourseInstructor(#courseId, authentication)")
    @SecurityRequirement(name = "bearerAuth")
    @Operation(summary = "Create a lesson")
    public ResponseEntity<LessonResponse> createLesson(
            @PathVariable Long courseId, @PathVariable Long moduleId,
            @Valid @RequestBody LessonRequest request) {
        LessonResponse created = contentService.createLesson(courseId, moduleId, request);
        return ResponseEntity.created(ServletUriComponentsBuilder.fromCurrentRequest()
                .path("/{id}").buildAndExpand(created.id()).toUri()).body(created);
    }

    @GetMapping("/{moduleId}/lessons/{lessonId}")
    @Operation(summary = "Get a lesson")
    public ResponseEntity<LessonResponse> getLesson(
            @PathVariable Long courseId, @PathVariable Long moduleId, @PathVariable Long lessonId) {
        return ResponseEntity.ok(contentService.getLesson(courseId, moduleId, lessonId));
    }

    @PutMapping("/{moduleId}/lessons/{lessonId}")
    @PreAuthorize("hasRole('ADMIN') or @ownership.isCourseInstructor(#courseId, authentication)")
    @SecurityRequirement(name = "bearerAuth")
    @Operation(summary = "Update a lesson")
    public ResponseEntity<LessonResponse> updateLesson(
            @PathVariable Long courseId, @PathVariable Long moduleId, @PathVariable Long lessonId,
            @Valid @RequestBody LessonRequest request) {
        return ResponseEntity.ok(contentService.updateLesson(courseId, moduleId, lessonId, request));
    }

    @DeleteMapping("/{moduleId}/lessons/{lessonId}")
    @PreAuthorize("hasRole('ADMIN') or @ownership.isCourseInstructor(#courseId, authentication)")
    @SecurityRequirement(name = "bearerAuth")
    @Operation(summary = "Delete a lesson")
    public ResponseEntity<Void> deleteLesson(
            @PathVariable Long courseId, @PathVariable Long moduleId, @PathVariable Long lessonId) {
        contentService.deleteLesson(courseId, moduleId, lessonId);
        return ResponseEntity.noContent().build();
    }
}
