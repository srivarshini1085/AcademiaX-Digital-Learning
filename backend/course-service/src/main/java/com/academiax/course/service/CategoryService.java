package com.academiax.course.service;

import com.academiax.course.dto.CategoryCourseCount;
import com.academiax.course.dto.CategoryRequest;
import com.academiax.course.dto.CategoryResponse;
import com.academiax.course.entity.Category;
import com.academiax.course.exception.ConflictException;
import com.academiax.course.exception.ResourceNotFoundException;
import com.academiax.course.repository.CategoryRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;

@Service
@RequiredArgsConstructor
public class CategoryService {

    private final CategoryRepository categoryRepository;

    @Transactional(readOnly = true)
    public Page<CategoryResponse> search(String keyword, Pageable pageable) {
        return categoryRepository.search(keyword, pageable).map(this::toResponse);
    }

    @Transactional(readOnly = true)
    public CategoryResponse get(Long id) {
        return toResponse(requireCategory(id));
    }

    @Transactional
    public CategoryResponse create(CategoryRequest request) {
        String name = request.name().trim();
        if (categoryRepository.findByNameIgnoreCase(name).isPresent()) {
            throw new ConflictException("Category already exists: " + name);
        }
        return toResponse(categoryRepository.save(Category.builder()
                .name(name).description(request.description()).build()));
    }

    @Transactional
    public CategoryResponse update(Long id, CategoryRequest request) {
        Category category = requireCategory(id);
        String name = request.name().trim();
        categoryRepository.findByNameIgnoreCase(name)
                .filter(existing -> !existing.getId().equals(id))
                .ifPresent(existing -> {
                    throw new ConflictException("Category already exists: " + name);
                });
        category.setName(name);
        category.setDescription(request.description());
        if (category.getCourses() != null) {
            category.getCourses().forEach(course -> course.setDepartment(name));
        }
        return toResponse(categoryRepository.save(category));
    }

    @Transactional
    public void delete(Long id) {
        Category category = requireCategory(id);
        if (!category.getCourses().isEmpty()) {
            throw new ConflictException("A category assigned to courses cannot be deleted");
        }
        categoryRepository.delete(category);
    }

    @Transactional(readOnly = true)
    public List<CategoryCourseCount> courseCounts() {
        return categoryRepository.countCoursesByCategory().stream()
                .map(row -> new CategoryCourseCount((String) row[0], ((Number) row[1]).longValue()))
                .toList();
    }

    private Category requireCategory(Long id) {
        return categoryRepository.findById(id)
                .orElseThrow(() -> new ResourceNotFoundException("Category not found with id: " + id));
    }

    private CategoryResponse toResponse(Category category) {
        return new CategoryResponse(category.getId(), category.getName(), category.getDescription(),
                category.getCreatedAt(), category.getUpdatedAt());
    }
}
