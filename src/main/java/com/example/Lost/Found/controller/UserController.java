package com.example.Lost.Found.controller;

import com.example.Lost.Found.dto.ChangePasswordRequest;
import com.example.Lost.Found.dto.ProfileResponse;
import com.example.Lost.Found.dto.UpdateProfileRequest;
import com.example.Lost.Found.service.UserService;
import jakarta.validation.Valid;
import java.util.Map;
import lombok.RequiredArgsConstructor;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.core.userdetails.UserDetails;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/users/me")
@RequiredArgsConstructor
public class UserController {
    private final UserService users;

    @GetMapping
    public ProfileResponse me(@AuthenticationPrincipal UserDetails principal) {
        return ProfileResponse.from(users.getByEmail(principal.getUsername()));
    }

    @PutMapping
    public ProfileResponse update(@AuthenticationPrincipal UserDetails principal,
                                  @Valid @RequestBody UpdateProfileRequest r) {
        return users.updateProfile(principal.getUsername(), r);
    }

    @PutMapping("/password")
    public Map<String, String> changePassword(@AuthenticationPrincipal UserDetails principal,
                                              @Valid @RequestBody ChangePasswordRequest r) {
        users.changePassword(principal.getUsername(), r);
        return Map.of("message", "Password changed. Please log in again.");
    }
}