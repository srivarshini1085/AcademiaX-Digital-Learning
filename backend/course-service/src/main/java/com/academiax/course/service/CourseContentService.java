package com.academiax.course.service;

import com.academiax.course.dto.CourseModuleRequest;
import com.academiax.course.dto.CourseModuleResponse;
import com.academiax.course.dto.LessonRequest;
import com.academiax.course.dto.LessonResponse;
import com.academiax.course.entity.Course;
import com.academiax.course.entity.CourseModule;
import com.academiax.course.entity.Lesson;
import com.academiax.course.exception.ResourceNotFoundException;
import com.academiax.course.repository.CourseModuleRepository;
import com.academiax.course.repository.CourseRepository;
import com.academiax.course.repository.LessonRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.HashSet;

@Service
@RequiredArgsConstructor
public class CourseContentService {

    private final CourseRepository courseRepository;
    private final CourseModuleRepository moduleRepository;
    private final LessonRepository lessonRepository;

    @Transactional(readOnly = true)
    public Page<CourseModuleResponse> listModules(Long courseId, String keyword, Pageable pageable) {
        requireCourse(courseId);
        return moduleRepository.searchByCourse(courseId, keyword, pageable)
                .map(module -> toModuleResponse(module, false));
    }

    @Transactional(readOnly = true)
    public CourseModuleResponse getModule(Long courseId, Long moduleId) {
        return toModuleResponse(requireModule(courseId, moduleId), true);
    }

    @Transactional
    public CourseModuleResponse createModule(Long courseId, CourseModuleRequest request) {
        CourseModule module = CourseModule.builder()
                .course(requireCourse(courseId))
                .title(request.title().trim())
                .description(request.description())
                .position(request.position())
                .lessons(new HashSet<>())
                .build();
        return toModuleResponse(moduleRepository.save(module), true);
    }

    @Transactional
    public CourseModuleResponse updateModule(Long courseId, Long moduleId, CourseModuleRequest request) {
        CourseModule module = requireModule(courseId, moduleId);
        module.setTitle(request.title().trim());
        module.setDescription(request.description());
        module.setPosition(request.position());
        return toModuleResponse(moduleRepository.save(module), true);
    }

    @Transactional
    public void deleteModule(Long courseId, Long moduleId) {
        moduleRepository.delete(requireModule(courseId, moduleId));
    }

    @Transactional(readOnly = true)
    public Page<LessonResponse> listLessons(Long courseId, Long moduleId, String keyword, Pageable pageable) {
        requireModule(courseId, moduleId);
        return lessonRepository.searchByModule(moduleId, keyword, pageable).map(this::toLessonResponse);
    }

    @Transactional(readOnly = true)
    public LessonResponse getLesson(Long courseId, Long moduleId, Long lessonId) {
        requireModule(courseId, moduleId);
        return toLessonResponse(lessonRepository.findByIdAndCourseModuleId(lessonId, moduleId)
                .orElseThrow(() -> new ResourceNotFoundException("Lesson not found with id: " + lessonId)));
    }

    @Transactional
    public LessonResponse createLesson(Long courseId, Long moduleId, LessonRequest request) {
        CourseModule module = requireModule(courseId, moduleId);
        Lesson lesson = Lesson.builder()
                .courseModule(module)
                .title(request.title().trim())
                .content(request.content())
                .position(request.position())
                .durationMinutes(request.durationMinutes())
                .build();
        return toLessonResponse(lessonRepository.save(lesson));
    }

    @Transactional
    public LessonResponse updateLesson(Long courseId, Long moduleId, Long lessonId, LessonRequest request) {
        CourseModule module = requireModule(courseId, moduleId);
        Lesson lesson = lessonRepository.findByIdAndCourseModuleId(lessonId, moduleId)
                .orElseThrow(() -> new ResourceNotFoundException("Lesson not found with id: " + lessonId));
        lesson.setCourseModule(module);
        lesson.setTitle(request.title().trim());
        lesson.setContent(request.content());
        lesson.setPosition(request.position());
        lesson.setDurationMinutes(request.durationMinutes());
        return toLessonResponse(lessonRepository.save(lesson));
    }

    @Transactional
    public void deleteLesson(Long courseId, Long moduleId, Long lessonId) {
        CourseModule module = requireModule(courseId, moduleId);
        Lesson lesson = lessonRepository.findByIdAndCourseModuleId(lessonId, moduleId)
                .orElseThrow(() -> new ResourceNotFoundException("Lesson not found with id: " + lessonId));
        module.getLessons().removeIf(existing -> existing.getId().equals(lessonId));
        moduleRepository.save(module);
        lessonRepository.delete(lesson);
    }

    private Course requireCourse(Long courseId) {
        return courseRepository.findByIdAndDeletedFalse(courseId)
                .orElseThrow(() -> new ResourceNotFoundException("Course not found with id: " + courseId));
    }

    private CourseModule requireModule(Long courseId, Long moduleId) {
        requireCourse(courseId);
        return moduleRepository.findByIdAndCourseId(moduleId, courseId)
                .orElseThrow(() -> new ResourceNotFoundException("Module not found with id: " + moduleId));
    }

    private CourseModuleResponse toModuleResponse(CourseModule module, boolean includeLessons) {
        return new CourseModuleResponse(module.getId(), module.getCourse().getId(), module.getTitle(),
                module.getDescription(), module.getPosition(), module.getCreatedAt(), module.getUpdatedAt(),
                includeLessons && module.getLessons() != null
                        ? module.getLessons().stream()
                                .sorted(java.util.Comparator.comparing(Lesson::getPosition))
                                .map(this::toLessonResponse).toList()
                        : java.util.List.of());
    }

    private LessonResponse toLessonResponse(Lesson lesson) {
        return new LessonResponse(lesson.getId(), lesson.getCourseModule().getId(), lesson.getTitle(),
                lesson.getContent(), lesson.getPosition(), lesson.getDurationMinutes(),
                lesson.getCreatedAt(), lesson.getUpdatedAt());
    }
}
