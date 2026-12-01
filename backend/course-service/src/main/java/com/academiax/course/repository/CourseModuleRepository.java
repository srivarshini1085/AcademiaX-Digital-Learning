package com.academiax.course.repository;

import com.academiax.course.entity.CourseModule;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.Optional;

public interface CourseModuleRepository extends JpaRepository<CourseModule, Long> {
    boolean existsByCourseId(Long courseId);

    @EntityGraph(attributePaths = "lessons")
    Optional<CourseModule> findByIdAndCourseId(Long id, Long courseId);

    @Query("SELECT m FROM CourseModule m WHERE m.course.id = :courseId " +
            "AND (:keyword IS NULL OR :keyword = '' OR LOWER(m.title) LIKE LOWER(CONCAT('%', :keyword, '%')))")
    Page<CourseModule> searchByCourse(@Param("courseId") Long courseId, @Param("keyword") String keyword,
                                      Pageable pageable);
}
