package com.academiax.payment.security;

import com.academiax.payment.entity.Payment;
import com.academiax.payment.repository.PaymentRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.security.core.Authentication;
import org.springframework.stereotype.Component;

@Component("ownership")
@RequiredArgsConstructor
public class OwnershipAuthorization {

    private final PaymentRepository paymentRepository;

    public boolean ownsPayment(Long paymentId, Authentication authentication) {
        Long userId = userId(authentication);
        if (userId == null) {
            return false;
        }
        return paymentRepository.findById(paymentId)
                .map(Payment::getStudentId)
                .map(userId::equals)
                .orElse(true);
    }

    public boolean isCurrentUser(Long userId, Authentication authentication) {
        Long currentId = userId(authentication);
        return currentId != null && currentId.equals(userId);
    }

    private Long userId(Authentication authentication) {
        if (authentication == null || !(authentication.getPrincipal() instanceof AuthenticatedUser user)) {
            return null;
        }
        return user.id();
    }
}
