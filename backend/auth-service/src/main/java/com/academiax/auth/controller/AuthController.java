package com.academiax.auth.controller;

import com.academiax.auth.dto.*;
import com.academiax.auth.entity.UserRole;
import com.academiax.auth.service.AuthService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.http.ResponseEntity;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.servlet.support.ServletUriComponentsBuilder;
import org.springframework.security.core.Authentication;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;

import java.util.List;
import java.util.Map;

@RestController
@RequestMapping("/auth")
@RequiredArgsConstructor
@Validated
@Tag(name = "Authentication & User Management", description = "JWT login, token rotation, user management, and security sessions")
public class AuthController {

    private final AuthService authService;

    @PostMapping("/register")
    @Operation(summary = "Register new student account (public, student role only)")
    public ResponseEntity<UserResponse> register(@Valid @RequestBody RegisterRequest request) {
        UserResponse created = authService.register(request);
        return ResponseEntity.created(ServletUriComponentsBuilder.fromCurrentContextPath()
                .path("/auth/users/{id}").buildAndExpand(created.getId()).toUri()).body(created);
    }

    @PostMapping("/login")
    @Operation(summary = "Authenticate user with email and password (enforces 5-attempt lockout)")
    public ResponseEntity<AuthResponse> login(@Valid @RequestBody AuthRequest request) {
        return ResponseEntity.ok(authService.login(request));
    }

    @PostMapping("/refresh")
    @Operation(summary = "Rotate refresh token and issue new token pair (detects token reuse)")
    public ResponseEntity<AuthResponse> refresh(@Valid @RequestBody RefreshTokenRequest request) {
        return ResponseEntity.ok(authService.refresh(request.getRefreshToken()));
    }

    @PostMapping("/logout")
    @PreAuthorize("isAuthenticated()")
    @Operation(summary = "Revoke current refresh token and terminate its family session")
    public ResponseEntity<Map<String, String>> logout(@Valid @RequestBody(required = false) RefreshTokenRequest request) {
        if (request != null && request.getRefreshToken() != null) {
            authService.logout(request.getRefreshToken());
        }
        return ResponseEntity.ok(Map.of("message", "Logged out successfully"));
    }

    @PostMapping("/logout-all")
    @PreAuthorize("isAuthenticated()")
    @SecurityRequirement(name = "bearerAuth")
    @Operation(summary = "Revoke all refresh token sessions across all devices for the current user")
    public ResponseEntity<Map<String, String>> logoutAll(Authentication authentication) {
        Long targetId = authService.getCurrentUser(authentication).getId();
        authService.logoutAll(targetId);
        return ResponseEntity.ok(Map.of("message", "All sessions successfully revoked"));
    }

    @GetMapping("/me")
    @PreAuthorize("isAuthenticated()")
    @SecurityRequirement(name = "bearerAuth")
    @Operation(summary = "Get current authenticated user profile")
    public ResponseEntity<UserResponse> me(Authentication authentication) {
        return ResponseEntity.ok(authService.getCurrentUser(authentication));
    }

    @GetMapping("/profile")
    @PreAuthorize("isAuthenticated()")
    @SecurityRequirement(name = "bearerAuth")
    @Operation(summary = "Get current user profile (using header or authentication context)")
    public ResponseEntity<UserResponse> getProfile(Authentication authentication) {
        return ResponseEntity.ok(authService.getCurrentUser(authentication));
    }

    @PutMapping("/profile")
    @PreAuthorize("isAuthenticated()")
    @SecurityRequirement(name = "bearerAuth")
    @Operation(summary = "Update current user profile (name, department)")
    public ResponseEntity<UserResponse> updateProfile(
            @Valid @RequestBody ProfileUpdateRequest request, Authentication authentication) {
        Long targetId = authService.getCurrentUser(authentication).getId();
        return ResponseEntity.ok(authService.updateProfile(targetId, request));
    }

    @PatchMapping("/profile")
    @PreAuthorize("isAuthenticated()")
    @SecurityRequirement(name = "bearerAuth")
    @Operation(summary = "Partially update the current user's profile")
    public ResponseEntity<UserResponse> patchProfile(
            @Valid @RequestBody ProfilePatchRequest request,
            Authentication authentication) {
        Long targetId = authService.getCurrentUser(authentication).getId();
        return ResponseEntity.ok(authService.patchProfile(targetId, request));
    }

    @GetMapping("/sessions")
    @PreAuthorize("isAuthenticated()")
    @SecurityRequirement(name = "bearerAuth")
    @Operation(summary = "List active session families for current user")
    public ResponseEntity<List<SessionResponse>> getSessions(Authentication authentication) {
        Long targetId = authService.getCurrentUser(authentication).getId();
        return ResponseEntity.ok(authService.getActiveSessions(targetId));
    }

    @GetMapping("/instructors")
    @Operation(summary = "Public faculty list (id, name, department) so the catalogue can show who teaches each course")
    public ResponseEntity<List<Map<String, Object>>> listInstructors() {
        return ResponseEntity.ok(authService.listInstructors());
    }

    @GetMapping("/directory")
    @PreAuthorize("hasAnyRole('ADMIN', 'INSTRUCTOR')")
    @SecurityRequirement(name = "bearerAuth")
    @Operation(summary = "Names for a set of user IDs, for rosters and admin tables (ADMIN or INSTRUCTOR)")
    public ResponseEntity<List<Map<String, Object>>> directory(
            @RequestParam List<Long> ids) {
        return ResponseEntity.ok(authService.directory(ids));
    }

    @GetMapping("/users/batch")
    @PreAuthorize("hasAnyRole('ADMIN', 'INTERNAL')")
    @Operation(summary = "Batch lookup of users by IDs, or matching students for an admin enrollment report")
    public ResponseEntity<List<UserResponse>> batchUsers(
            @RequestParam(required = false) List<Long> ids,
            @RequestParam(required = false) String search) {
        return ResponseEntity.ok(authService.batchUsers(ids, search));
    }

    // Admin endpoints
    @PostMapping("/users/instructors")
    @PreAuthorize("hasRole('ADMIN')")
    @SecurityRequirement(name = "bearerAuth")
    @Operation(summary = "Create instructor account (ADMIN only)")
    public ResponseEntity<UserResponse> createInstructor(@Valid @RequestBody InstructorCreateRequest request) {
        UserResponse created = authService.createInstructor(request);
        return ResponseEntity.created(ServletUriComponentsBuilder.fromCurrentContextPath()
                .path("/auth/users/{id}").buildAndExpand(created.getId()).toUri()).body(created);
    }

    @GetMapping("/users")
    @PreAuthorize("hasRole('ADMIN')")
    @SecurityRequirement(name = "bearerAuth")
    @Operation(summary = "List all users with search, role filter, and pagination (ADMIN only)")
    public ResponseEntity<PageResponse<UserResponse>> listUsers(
            @RequestParam(required = false) String keyword,
            @RequestParam(required = false) UserRole roleFilter,
            @RequestParam(required = false) Boolean active,
            @RequestParam(defaultValue = "0") @Min(0) int page,
            @RequestParam(defaultValue = "10") @Min(1) @Max(100) int size) {
        PageRequest pageRequest = PageRequest.of(page, size, Sort.by(Sort.Direction.DESC, "id"));
        return ResponseEntity.ok(PageResponse.from(authService.listUsers(keyword, roleFilter, active, pageRequest)));
    }

    @GetMapping("/users/{id}")
    @PreAuthorize("hasRole('ADMIN')")
    @SecurityRequirement(name = "bearerAuth")
    @Operation(summary = "Get user by ID (ADMIN only)")
    public ResponseEntity<UserResponse> getUserById(@PathVariable Long id) {
        return ResponseEntity.ok(authService.getUserById(id));
    }

    @PutMapping("/users/{id}")
    @PreAuthorize("hasRole('ADMIN')")
    @SecurityRequirement(name = "bearerAuth")
    @Operation(summary = "Update user details or role (ADMIN only)")
    public ResponseEntity<UserResponse> updateUser(@PathVariable Long id, @Valid @RequestBody UserUpdateRequest request) {
        return ResponseEntity.ok(authService.updateUser(id, request));
    }

    @PutMapping("/users/{id}/status")
    @PreAuthorize("hasRole('ADMIN')")
    @SecurityRequirement(name = "bearerAuth")
    @Operation(summary = "Activate or deactivate a user account (ADMIN only)")
    public ResponseEntity<UserResponse> toggleUserStatus(
            @PathVariable Long id, @RequestParam boolean active) {
        return ResponseEntity.ok(authService.toggleUserStatus(id, active));
    }

    @GetMapping("/users/stats")
    @PreAuthorize("hasRole('ADMIN')")
    @SecurityRequirement(name = "bearerAuth")
    @Operation(summary = "Get user counts by role (ADMIN only)")
    public ResponseEntity<Map<String, Object>> getUserStats() {
        return ResponseEntity.ok(authService.getUserStats());
    }
}
