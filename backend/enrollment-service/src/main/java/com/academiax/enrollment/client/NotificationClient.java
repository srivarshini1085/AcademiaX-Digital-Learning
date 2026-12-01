package com.academiax.enrollment.client;

import io.github.resilience4j.retry.annotation.Retry;
import org.springframework.cloud.openfeign.FeignClient;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;

import java.util.Map;

@FeignClient(name = "NOTIFICATION-SERVICE", fallbackFactory = NotificationClientFallbackFactory.class)
public interface NotificationClient {

    @Retry(name = "NOTIFICATIONSERVICE")
    @PostMapping("/notifications")
    Map<String, Object> sendNotification(@RequestBody Map<String, Object> request);
}

