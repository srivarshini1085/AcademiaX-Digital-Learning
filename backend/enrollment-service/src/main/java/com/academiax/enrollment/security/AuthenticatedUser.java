package com.academiax.enrollment.security;

public record AuthenticatedUser(Long id, String email, String role) {
}
