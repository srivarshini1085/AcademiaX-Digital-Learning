package com.academiax.notification.security;

import com.academiax.notification.entity.Notification;
import com.academiax.notification.repository.NotificationRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.security.core.Authentication;
import org.springframework.stereotype.Component;

@Component("ownership")
@RequiredArgsConstructor
public class OwnershipAuthorization {

    private final NotificationRepository notificationRepository;

    public boolean ownsNotification(Long notificationId, Authentication authentication) {
        Long userId = userId(authentication);
        if (userId == null) {
            return false;
        }
        return notificationRepository.findById(notificationId)
                .map(Notification::getUserId)
                .map(userId::equals)
                .orElse(true);
    }

    private Long userId(Authentication authentication) {
        if (authentication == null || !(authentication.getPrincipal() instanceof AuthenticatedUser user)) {
            return null;
        }
        return user.id();
    }
}
