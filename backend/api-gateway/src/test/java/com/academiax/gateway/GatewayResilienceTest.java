package com.academiax.gateway;

import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.Test;
import org.springframework.cloud.gateway.filter.GatewayFilterChain;
import org.springframework.http.HttpStatus;
import org.springframework.mock.http.server.reactive.MockServerHttpRequest;
import org.springframework.mock.web.server.MockServerWebExchange;
import reactor.core.publisher.Mono;

import static org.junit.jupiter.api.Assertions.assertEquals;

class GatewayResilienceTest {

    @Test
    void fallbackReturnsServiceUnavailableApiError() {
        GatewayFallbackController controller = new GatewayFallbackController();
        MockServerWebExchange exchange = MockServerWebExchange.from(
                MockServerHttpRequest.get("/courses/1")
                        .header("X-Correlation-Id", "test-correlation-id")
                        .build());

        var response = controller.fallback(exchange);

        assertEquals(HttpStatus.SERVICE_UNAVAILABLE, response.getStatusCode());
        assertEquals(503, response.getBody().status());
        assertEquals("/courses/1", response.getBody().path());
        assertEquals("test-correlation-id", response.getBody().correlationId());
    }

    @Test
    void limiterRejectsRequestsAboveThePerMinuteLimit() {
        GatewayRateLimiterFilter limiter = new GatewayRateLimiterFilter(new ObjectMapper());
        GatewayFilterChain chain = exchange -> Mono.empty();
        MockServerWebExchange lastExchange = null;

        for (int requestNumber = 0; requestNumber < 121; requestNumber++) {
            lastExchange = MockServerWebExchange.from(MockServerHttpRequest.get("/courses").build());
            limiter.filter(lastExchange, chain).block();
        }

        assertEquals(HttpStatus.TOO_MANY_REQUESTS, lastExchange.getResponse().getStatusCode());
    }
}
