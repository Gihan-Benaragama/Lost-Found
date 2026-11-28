package com.example.Lost.Found.controller;

import com.example.Lost.Found.dto.ProfileResponse;
import com.example.Lost.Found.service.UserService;
import java.util.List;
import java.util.Map;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/admin/users")
@RequiredArgsConstructor
public class AdminController {
    private final UserService users;

    @GetMapping
    public List<ProfileResponse> all() { return users.listAll(); }

    @PatchMapping("/{id}/block")
    public Map<String, String> block(@PathVariable Long id) {
        users.setBlocked(id, true);
        return Map.of("message", "User blocked");
    }

    @PatchMapping("/{id}/unblock")
    public Map<String, String> unblock(@PathVariable Long id) {
        users.setBlocked(id, false);
        return Map.of("message", "User unblocked");
    }
}
