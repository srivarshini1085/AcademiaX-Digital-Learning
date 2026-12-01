package com.academiax.enrollment.client;

import com.academiax.enrollment.exception.DownstreamServiceUnavailableException;
import org.springframework.cloud.openfeign.FallbackFactory;
import org.springframework.stereotype.Component;

import java.util.List;
import java.util.Map;

@Component
public class AuthClientFallbackFactory implements FallbackFactory<AuthClient> {
    @Override
    public AuthClient create(Throwable cause) {
        return new AuthClient() {
            @Override
            public List<Map<String, Object>> getUsersByIds(List<Long> ids) {
                throw unavailable(cause);
            }

            @Override
            public List<Map<String, Object>> searchStudents(String search) {
                throw unavailable(cause);
            }

            @Override
            public Map<String, Object> getUserStats() {
                throw unavailable(cause);
            }
        };
    }

    private DownstreamServiceUnavailableException unavailable(Throwable cause) {
        return new DownstreamServiceUnavailableException("Auth service", cause);
    }
}
