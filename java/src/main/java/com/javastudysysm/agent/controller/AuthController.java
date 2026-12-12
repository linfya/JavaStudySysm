package com.javastudysysm.agent.controller;

import com.javastudysysm.agent.dto.auth.AuthSessionResponse;
import com.javastudysysm.agent.dto.auth.AuthSessionUserResponse;
import com.javastudysysm.agent.dto.auth.LoginRequest;
import com.javastudysysm.agent.dto.auth.RegisterRequest;
import com.javastudysysm.agent.dto.common.ApiResponse;
import com.javastudysysm.agent.service.AuthService;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpHeaders;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/auth")
@RequiredArgsConstructor
public class AuthController {

    private final AuthService authService;

    @PostMapping("/login")
    public ApiResponse<AuthSessionResponse> login(@Valid @RequestBody LoginRequest request) {
        return ApiResponse.success(authService.login(request));
    }

    @PostMapping("/register")
    public ApiResponse<AuthSessionResponse> register(@Valid @RequestBody RegisterRequest request) {
        return ApiResponse.success(authService.register(request));
    }

    @PostMapping("/logout")
    public ApiResponse<Void> logout(@RequestHeader(value = HttpHeaders.AUTHORIZATION, required = false) String authorization) {
        authService.logout(authorization);
        return ApiResponse.success(null);
    }

    @GetMapping("/me")
    public ApiResponse<AuthSessionUserResponse> currentUser() {
        return ApiResponse.success(authService.currentUser());
    }
}
