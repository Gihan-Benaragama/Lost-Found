package com.example.Lost.Found.dto;

import com.example.Lost.Found.entity.Notification;
import com.example.Lost.Found.enums.NotificationType;

import java.time.Instant;

public record NotificationResponse(Long id, NotificationType type, String title, String message,
                                   String link, boolean seen, Instant createdAt) {
    public static NotificationResponse from(Notification n) {
        return new NotificationResponse(n.getId(), n.getType(), n.getTitle(), n.getMessage(),
                n.getLink(), n.isSeen(), n.getCreatedAt());
    }
}