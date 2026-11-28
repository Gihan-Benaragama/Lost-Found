package com.example.Lost.Found.controller;

import com.example.Lost.Found.auth.AuthService;
import com.example.Lost.Found.dto.AuthResponse;
import com.example.Lost.Found.dto.ForgotPasswordRequest;
import com.example.Lost.Found.dto.LoginRequest;
import com.example.Lost.Found.dto.RefreshRequest;
import com.example.Lost.Found.dto.RegisterRequest;
import com.example.Lost.Found.dto.ResetPasswordRequest;
import jakarta.validation.Valid;
import java.util.Map;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/auth")
@RequiredArgsConstructor
public class AuthController {
    private final AuthService auth;

    @PostMapping("/register")
    public ResponseEntity<Map<String, String>> register(@Valid @RequestBody RegisterRequest r) {
        auth.register(r);
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(Map.of("message", "Registered. You can log in now; email verification is optional."));
    }

    @PostMapping("/verify-email")
    public Map<String, String> verify(@RequestParam String token) {
        auth.verifyEmail(token);
        return Map.of("message", "Email verified. You can now log in.");
    }

    @PostMapping("/login")
    public AuthResponse login(@Valid @RequestBody LoginRequest r) { return auth.login(r); }

    @PostMapping("/refresh")
    public AuthResponse refresh(@Valid @RequestBody RefreshRequest r) { return auth.refresh(r.refreshToken()); }

    @PostMapping("/logout")
    public Map<String, String> logout(@Valid @RequestBody RefreshRequest r) {
        auth.logout(r.refreshToken());
        return Map.of("message", "Logged out");
    }

    @PostMapping("/forgot-password")
    public Map<String, String> forgot(@Valid @RequestBody ForgotPasswordRequest r) {
        auth.forgotPassword(r.email());
        return Map.of("message", "If that email exists, a reset link has been sent.");
    }

    @PostMapping("/reset-password")
    public Map<String, String> reset(@Valid @RequestBody ResetPasswordRequest r) {
        auth.resetPassword(r);
        return Map.of("message", "Password updated. Please log in.");
    }
}