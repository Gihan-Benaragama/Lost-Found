package com.example.Lost.Found.dto;

import com.example.Lost.Found.entity.ContactPreference;
import com.example.Lost.Found.entity.Role;
import com.example.Lost.Found.entity.User;

public record ProfileResponse(
        Long id,
        String fullName,
        String email,
        Role role,
        String faculty,
        String batch,
        String phone,
        ContactPreference contactPreference,
        boolean blocked) {
    public static ProfileResponse from(User user) {
        return new ProfileResponse(user.getId(), user.getFullName(), user.getEmail(), user.getRole(),
                user.getFaculty(), user.getBatch(), user.getPhone(), user.getContactPreference(), user.isBlocked());
    }
}
