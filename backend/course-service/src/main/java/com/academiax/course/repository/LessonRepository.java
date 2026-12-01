package com.academiax.course.repository;

import com.academiax.course.entity.Lesson;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.Optional;

public interface LessonRepository extends JpaRepository<Lesson, Long> {
    @EntityGraph(attributePaths = "courseModule")
    Optional<Lesson> findByIdAndCourseModuleId(Long id, Long moduleId);

    @Query("SELECT l FROM Lesson l WHERE l.courseModule.id = :moduleId " +
            "AND (:keyword IS NULL OR :keyword = '' OR LOWER(l.title) LIKE LOWER(CONCAT('%', :keyword, '%')) " +
            "OR LOWER(l.content) LIKE LOWER(CONCAT('%', :keyword, '%')))")
    Page<Lesson> searchByModule(@Param("moduleId") Long moduleId, @Param("keyword") String keyword,
                                Pageable pageable);
}
