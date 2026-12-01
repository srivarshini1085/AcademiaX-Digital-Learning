package com.academiax.payment.security;

public record AuthenticatedUser(Long id, String email, String role) {
}
