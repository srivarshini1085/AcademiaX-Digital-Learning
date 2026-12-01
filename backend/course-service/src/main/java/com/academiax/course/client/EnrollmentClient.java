package com.academiax.course.client;

import io.github.resilience4j.retry.annotation.Retry;
import org.springframework.cloud.openfeign.FeignClient;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestParam;

import java.util.Map;

@FeignClient(name = "ENROLLMENT-SERVICE", fallbackFactory = EnrollmentClientFallbackFactory.class)
public interface EnrollmentClient {

    @Retry(name = "ENROLLMENTSERVICE")
    @GetMapping("/enrollments/count")
    Map<String, Object> countActiveEnrollments(@RequestParam("courseId") Long courseId);
}

