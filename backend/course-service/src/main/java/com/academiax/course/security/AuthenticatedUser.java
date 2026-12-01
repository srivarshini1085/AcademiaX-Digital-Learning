package com.academiax.course.security;

public record AuthenticatedUser(Long id, String email, String role) {
}
