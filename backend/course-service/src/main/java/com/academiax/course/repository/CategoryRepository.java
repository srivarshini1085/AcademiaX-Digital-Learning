package com.academiax.course.repository;

import com.academiax.course.entity.Category;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;
import java.util.Optional;

public interface CategoryRepository extends JpaRepository<Category, Long> {
    Optional<Category> findByNameIgnoreCase(String name);

    long countById(Long id);

    @Query("SELECT c FROM Category c WHERE :keyword IS NULL OR :keyword = '' " +
            "OR LOWER(c.name) LIKE LOWER(CONCAT('%', :keyword, '%')) " +
            "OR LOWER(c.description) LIKE LOWER(CONCAT('%', :keyword, '%'))")
    Page<Category> search(@Param("keyword") String keyword, Pageable pageable);

    @Query("SELECT category.name, COUNT(course) FROM Course course JOIN course.category category " +
            "WHERE course.deleted = false GROUP BY category.id, category.name")
    List<Object[]> countCoursesByCategory();
}
