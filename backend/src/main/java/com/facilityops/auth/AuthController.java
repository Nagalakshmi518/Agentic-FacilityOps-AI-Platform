package com.facilityops.auth;

import com.facilityops.auth.AuthDtos.*;
import com.facilityops.common.dto.ApiResponse;
import com.facilityops.common.dto.PageResponse;
import jakarta.validation.Valid;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.*;

import java.util.UUID;

@RestController
@RequestMapping("/api/v1")
public class AuthController {

    private final AuthService authService;

    public AuthController(AuthService authService) {
        this.authService = authService;
    }

    @PostMapping("/auth/login")
    public ApiResponse<AuthTokenResponse> login(@Valid @RequestBody LoginRequest request) {
        return ApiResponse.ok(authService.login(request));
    }

    @PostMapping("/auth/register")
    @PreAuthorize("hasRole('ADMIN')")
    public ApiResponse<UserDto> register(@Valid @RequestBody RegisterRequest request) {
        return ApiResponse.ok(authService.register(request));
    }

    @GetMapping("/auth/me")
    public ApiResponse<UserDto> me(Authentication authentication) {
        return ApiResponse.ok(authService.getProfile(authentication.getName()));
    }

    @GetMapping("/users")
    @PreAuthorize("hasRole('ADMIN')")
    public ApiResponse<PageResponse<UserDto>> listUsers(
            @RequestParam(required = false) Role role,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size) {
        return ApiResponse.ok(authService.listUsers(role, PageRequest.of(page, Math.min(size, 100), Sort.by("createdAt").descending())));
    }

    @PatchMapping("/users/{id}/role")
    @PreAuthorize("hasRole('ADMIN')")
    public ApiResponse<UserDto> updateRole(@PathVariable UUID id, @RequestParam Role role) {
        return ApiResponse.ok(authService.updateRole(id, role));
    }

    @PatchMapping("/users/{id}/toggle-active")
    @PreAuthorize("hasRole('ADMIN')")
    public ApiResponse<UserDto> toggleActive(@PathVariable UUID id) {
        return ApiResponse.ok(authService.toggleActive(id));
    }
}
