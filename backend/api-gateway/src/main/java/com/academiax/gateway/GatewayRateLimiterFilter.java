package com.academiax.gateway;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.springframework.core.Ordered;
import org.springframework.core.io.buffer.DataBuffer;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Component;
import org.springframework.web.server.ServerWebExchange;
import org.springframework.cloud.gateway.filter.GatewayFilterChain;
import org.springframework.cloud.gateway.filter.GlobalFilter;
import reactor.core.publisher.Mono;

import java.time.Instant;
import java.util.concurrent.ConcurrentHashMap;

@Component
public class GatewayRateLimiterFilter implements GlobalFilter, Ordered {

    private static final long WINDOW_MILLIS = 60_000;
    private static final int REQUEST_LIMIT = 120;
    private static final int MAX_TRACKED_CLIENTS = 10_000;

    private final ConcurrentHashMap<String, RequestWindow> clients = new ConcurrentHashMap<>();
    private final ObjectMapper objectMapper;

    public GatewayRateLimiterFilter(ObjectMapper objectMapper) {
        this.objectMapper = objectMapper;
    }

    @Override
    public Mono<Void> filter(ServerWebExchange exchange, GatewayFilterChain chain) {
        var remoteAddress = exchange.getRequest().getRemoteAddress();
        String clientId = remoteAddress == null ? "unknown"
                : remoteAddress.getAddress() == null ? remoteAddress.getHostString()
                : remoteAddress.getAddress().getHostAddress();
        long now = System.currentTimeMillis();
        if (!clients.containsKey(clientId) && clients.size() >= MAX_TRACKED_CLIENTS) {
            clients.entrySet().removeIf(entry -> now - entry.getValue().startedAt > WINDOW_MILLIS);
            if (clients.size() >= MAX_TRACKED_CLIENTS) {
                return writeRateLimitError(exchange);
            }
        }
        RequestWindow window = clients.computeIfAbsent(clientId, key -> new RequestWindow(now));

        if (!window.allow(now)) {
            return writeRateLimitError(exchange);
        }
        return chain.filter(exchange);
    }

    @Override
    public int getOrder() {
        return Ordered.HIGHEST_PRECEDENCE + 10;
    }

    private Mono<Void> writeRateLimitError(ServerWebExchange exchange) {
        exchange.getResponse().setStatusCode(HttpStatus.TOO_MANY_REQUESTS);
        exchange.getResponse().getHeaders().setContentType(MediaType.APPLICATION_JSON);
        GatewayFallbackController.ApiError error = new GatewayFallbackController.ApiError(
                Instant.now().toString(),
                HttpStatus.TOO_MANY_REQUESTS.value(),
                HttpStatus.TOO_MANY_REQUESTS.getReasonPhrase(),
                "Request rate limit exceeded. Please try again shortly.",
                exchange.getRequest().getPath().value(),
                exchange.getRequest().getHeaders().getFirst("X-Correlation-Id"),
                null);
        byte[] body;
        try {
            body = objectMapper.writeValueAsBytes(error);
        } catch (JsonProcessingException ex) {
            return Mono.error(ex);
        }
        DataBuffer buffer = exchange.getResponse().bufferFactory().wrap(body);
        return exchange.getResponse().writeWith(Mono.just(buffer));
    }

    private static final class RequestWindow {
        private long startedAt;
        private int requestCount;

        private RequestWindow(long startedAt) {
            this.startedAt = startedAt;
        }

        private synchronized boolean allow(long now) {
            if (now - startedAt >= WINDOW_MILLIS) {
                startedAt = now;
                requestCount = 0;
            }
            return ++requestCount <= REQUEST_LIMIT;
        }
    }
}
