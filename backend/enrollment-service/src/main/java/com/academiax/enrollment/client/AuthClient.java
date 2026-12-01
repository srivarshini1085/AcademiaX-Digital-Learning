package com.academiax.enrollment.client;

import io.github.resilience4j.retry.annotation.Retry;
import org.springframework.cloud.openfeign.FeignClient;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestParam;

import java.util.List;
import java.util.Map;

@FeignClient(name = "AUTH-SERVICE", fallbackFactory = AuthClientFallbackFactory.class)
public interface AuthClient {
    @Retry(name = "AUTHSERVICE")
    @GetMapping("/auth/users/batch")
    List<Map<String, Object>> getUsersByIds(@RequestParam("ids") List<Long> ids);

    @Retry(name = "AUTHSERVICE")
    @GetMapping("/auth/users/batch")
    List<Map<String, Object>> searchStudents(@RequestParam("search") String search);

    @Retry(name = "AUTHSERVICE")
    @GetMapping("/auth/users/stats")
    Map<String, Object> getUserStats();
}
