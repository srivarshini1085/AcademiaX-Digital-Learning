package com.academiax.enrollment.config;

import feign.RequestInterceptor;
import feign.RequestTemplate;
import org.slf4j.MDC;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.web.context.request.RequestContextHolder;
import org.springframework.web.context.request.ServletRequestAttributes;
import org.springframework.stereotype.Component;

/** Forwards the caller's X-Correlation-Id on every Feign call so one request can be traced across services. */
@Component
public class CorrelationIdFeignInterceptor implements RequestInterceptor {

    @Value("${internal.token}")
    private String internalToken;

    @Override
    public void apply(RequestTemplate template) {
        template.header("X-Internal-Token", internalToken);
        String correlationId = MDC.get("correlationId");
        if (correlationId != null && !template.headers().containsKey("X-Correlation-Id")) {
            template.header("X-Correlation-Id", correlationId);
        }
        if (RequestContextHolder.getRequestAttributes() instanceof ServletRequestAttributes attributes) {
            String authorization = attributes.getRequest().getHeader("Authorization");
            if (authorization != null && !template.headers().containsKey("Authorization")) {
                template.header("Authorization", authorization);
            }
        }
    }
}
