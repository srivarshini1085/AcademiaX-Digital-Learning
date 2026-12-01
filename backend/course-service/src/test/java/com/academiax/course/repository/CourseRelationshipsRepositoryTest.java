package com.academiax.course.repository;

import com.academiax.course.config.JpaAuditingConfiguration;
import com.academiax.course.entity.Category;
import com.academiax.course.entity.Course;
import com.academiax.course.entity.CourseModule;
import com.academiax.course.entity.Lesson;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.orm.jpa.DataJpaTest;
import org.springframework.context.annotation.Import;
import org.springframework.data.domain.PageRequest;
import org.springframework.test.context.ActiveProfiles;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.HashSet;

import static org.assertj.core.api.Assertions.assertThat;

@DataJpaTest(properties = {
        "spring.datasource.url=jdbc:h2:mem:course_relationships;DB_CLOSE_DELAY=-1;MODE=MySQL",
        "spring.jpa.hibernate.ddl-auto=validate"
})
@ActiveProfiles("test")
@Import(JpaAuditingConfiguration.class)
class CourseRelationshipsRepositoryTest {
    @Autowired
    private CategoryRepository categoryRepository;

    @Autowired
    private CourseRepository courseRepository;

    @Autowired
    private CourseModuleRepository moduleRepository;

    @Autowired
    private LessonRepository lessonRepository;

    @Test
    void savesOrderedContentAndRemovesOrphanedModuleAndLesson() {
        Category category = categoryRepository.save(Category.builder().name("Science").description("Science").build());
        Course course = courseRepository.save(Course.builder()
                .code("SCI-101")
                .title("Science")
                .instructorId(1L)
                .department("Science")
                .category(category)
                .modules(new ArrayList<>())
                .level("UNDERGRADUATE")
                .credits(3)
                .totalSeats(20)
                .availableSeats(20)
                .tuitionFee(BigDecimal.valueOf(100))
                .semester("Fall")
                .academicYear("2026")
                .enrollmentDeadline(LocalDateTime.now().plusDays(10))
                .deleted(false)
                .build());
        CourseModule module = CourseModule.builder()
                .course(course)
                .title("Introduction")
                .position(1)
                .lessons(new HashSet<>())
                .build();
        course.getModules().add(module);
        courseRepository.saveAndFlush(course);

        CourseModule savedModule = moduleRepository.searchByCourse(course.getId(), null, PageRequest.of(0, 10))
                .getContent().get(0);
        Lesson lesson = Lesson.builder()
                .courseModule(savedModule)
                .title("First lesson")
                .position(1)
                .durationMinutes(30)
                .build();
        savedModule.getLessons().add(lesson);
        moduleRepository.saveAndFlush(savedModule);

        assertThat(courseRepository.findDetailsById(course.getId()).orElseThrow().getModules())
                .hasSize(1);
        assertThat(moduleRepository.searchByCourse(course.getId(), null, PageRequest.of(0, 10)).getContent())
                .hasSize(1);
        Lesson persistedLesson = lessonRepository.searchByModule(savedModule.getId(), null, PageRequest.of(0, 10))
                .getContent().get(0);
        assertThat(categoryRepository.countCoursesByCategory())
                .anySatisfy(row -> assertThat(((Number) row[1]).longValue()).isEqualTo(1));

        Course persistedCourse = courseRepository.findById(course.getId()).orElseThrow();
        persistedCourse.getModules().clear();
        courseRepository.saveAndFlush(persistedCourse);

        assertThat(moduleRepository.existsById(savedModule.getId())).isFalse();
        assertThat(lessonRepository.existsById(persistedLesson.getId())).isFalse();
    }
}
