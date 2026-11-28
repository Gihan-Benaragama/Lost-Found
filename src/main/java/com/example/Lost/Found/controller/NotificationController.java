package com.example.Lost.Found.controller;

import com.example.Lost.Found.dto.NotificationResponse;
import com.example.Lost.Found.dto.PageResponse;
import com.example.Lost.Found.dto.PreferencesRequest;
import com.example.Lost.Found.service.NotificationService;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.core.userdetails.UserDetails;
import org.springframework.web.bind.annotation.*;

import java.util.Map;

@RestController
@RequestMapping("/api/notifications")
@RequiredArgsConstructor
public class NotificationController {
    private final NotificationService notifications;

    @GetMapping
    public PageResponse<NotificationResponse> list(@AuthenticationPrincipal UserDetails me,
                                                   @RequestParam(defaultValue = "0") int page,
                                                   @RequestParam(defaultValue = "20") int size) {
        return notifications.list(me.getUsername(), page, size);
    }

    @GetMapping("/unread-count")
    public Map<String, Long> unread(@AuthenticationPrincipal UserDetails me) {
        return Map.of("count", notifications.unread(me.getUsername()));
    }

    @PostMapping("/{id}/read")
    public ResponseEntity<Void> read(@AuthenticationPrincipal UserDetails me, @PathVariable Long id) {
        notifications.markRead(me.getUsername(), id);
        return ResponseEntity.noContent().build();
    }

    @PostMapping("/read-all")
    public ResponseEntity<Void> readAll(@AuthenticationPrincipal UserDetails me) {
        notifications.markAllRead(me.getUsername());
        return ResponseEntity.noContent().build();
    }

    @GetMapping("/preferences")
    public Map<String, Boolean> prefs(@AuthenticationPrincipal UserDetails me) {
        return Map.of("emailEnabled", notifications.emailEnabled(me.getUsername()));
    }

    @PutMapping("/preferences")
    public Map<String, Boolean> setPrefs(@AuthenticationPrincipal UserDetails me,
                                         @Valid @RequestBody PreferencesRequest body) {
        return Map.of("emailEnabled", notifications.setEmailEnabled(me.getUsername(), body.emailEnabled()));
    }
}
