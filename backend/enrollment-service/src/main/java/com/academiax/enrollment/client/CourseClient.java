package com.academiax.enrollment.client;

import io.github.resilience4j.retry.annotation.Retry;
import org.springframework.cloud.openfeign.FeignClient;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestParam;

import java.util.Map;
import java.util.List;

@FeignClient(name = "COURSE-SERVICE", fallbackFactory = CourseClientFallbackFactory.class)
public interface CourseClient {

    @Retry(name = "COURSESERVICE")
    @GetMapping("/courses/{id}")
    Map<String, Object> getCourse(@PathVariable("id") Long id);

    @Retry(name = "COURSESERVICE")
    @GetMapping("/courses/batch")
    List<Map<String, Object>> getCoursesByIds(@RequestParam("ids") List<Long> ids);

    @Retry(name = "COURSESERVICE")
    @GetMapping("/courses")
    Map<String, Object> searchByCode(@RequestParam("courseCode") String courseCode);

    @Retry(name = "COURSESERVICE")
    @PutMapping("/courses/{id}/reserve-seat")
    Map<String, Object> reserveSeat(@PathVariable("id") Long id);

    @Retry(name = "COURSESERVICE")
    @PutMapping("/courses/{id}/release-seat")
    Map<String, Object> releaseSeat(@PathVariable("id") Long id);
}
