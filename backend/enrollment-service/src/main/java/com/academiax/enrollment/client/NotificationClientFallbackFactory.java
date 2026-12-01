package com.academiax.enrollment.client;

import com.academiax.enrollment.exception.DownstreamServiceUnavailableException;
import org.springframework.cloud.openfeign.FallbackFactory;
import org.springframework.stereotype.Component;

@Component
public class NotificationClientFallbackFactory implements FallbackFactory<NotificationClient> {

    @Override
    public NotificationClient create(Throwable cause) {
        return request -> {
            throw new DownstreamServiceUnavailableException("Notification service", cause);
        };
    }
}
