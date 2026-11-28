package com.example.Lost.Found.dto;

import com.example.Lost.Found.entity.ContactPreference;
import jakarta.validation.constraints.NotBlank;

public record UpdateProfileRequest(
        @NotBlank String fullName,
        String faculty,
        String batch,
        String phone,
        ContactPreference contactPreference) {}
