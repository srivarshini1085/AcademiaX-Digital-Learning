package com.academiax.gateway;

import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.server.ServerWebExchange;

import java.time.Instant;
import java.util.Map;

@RestController
public class GatewayFallbackController {

    @RequestMapping("/fallback")
    public ResponseEntity<ApiError> fallback(ServerWebExchange exchange) {
        ApiError error = new ApiError(
                Instant.now().toString(),
                HttpStatus.SERVICE_UNAVAILABLE.value(),
                HttpStatus.SERVICE_UNAVAILABLE.getReasonPhrase(),
                "The requested service is temporarily unavailable. Please try again shortly.",
                exchange.getRequest().getPath().value(),
                exchange.getRequest().getHeaders().getFirst("X-Correlation-Id"),
                null);
        return ResponseEntity.status(HttpStatus.SERVICE_UNAVAILABLE).body(error);
    }

    public record ApiError(
            String timestamp,
            int status,
            String error,
            String message,
            String path,
            String correlationId,
            Map<String, String> fieldErrors) {
    }
}
