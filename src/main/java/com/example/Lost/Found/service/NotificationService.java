package com.example.Lost.Found.service;

import com.example.Lost.Found.dto.NotificationResponse;
import com.example.Lost.Found.dto.PageResponse;
import com.example.Lost.Found.entity.Notification;
import com.example.Lost.Found.entity.User;
import com.example.Lost.Found.enums.NotificationType;
import com.example.Lost.Found.exception.ApiException;
import com.example.Lost.Found.repo.NotificationRepository;
import com.example.Lost.Found.repo.UserRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.PageRequest;
import org.springframework.http.HttpStatus;
import org.springframework.messaging.simp.SimpMessagingTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@RequiredArgsConstructor
public class NotificationService {
    private final NotificationRepository notificationRepo;
    private final UserRepository userRepo;
    private final NotificationMailer mailer;
    private final SimpMessagingTemplate messaging;

    @Transactional(readOnly = true)
    public PageResponse<NotificationResponse> list(String email, int page, int size) {
        if (page < 0 || size < 1 || size > 100) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "Invalid notification page.");
        }
        User user = findUser(email);
        return PageResponse.of(notificationRepo.findByUserOrderByCreatedAtDescIdDesc(
                user, PageRequest.of(page, size)).map(NotificationResponse::from));
    }

    @Transactional(readOnly = true)
    public long unread(String email) {
        return notificationRepo.countByUserAndSeenFalse(findUser(email));
    }

    @Transactional
    public void markRead(String email, Long id) {
        User user = findUser(email);
        Notification notification = notificationRepo.findByIdAndUser(id, user)
                .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "Notification not found."));
        notification.setSeen(true);
    }

    @Transactional
    public void markAllRead(String email) {
        notificationRepo.markAllSeen(findUser(email));
    }

    @Transactional(readOnly = true)
    public boolean emailEnabled(String email) {
        return findUser(email).isEmailNotifications();
    }

    @Transactional
    public boolean setEmailEnabled(String email, Boolean enabled) {
        User user = findUser(email);
        user.setEmailNotifications(enabled);
        return user.isEmailNotifications();
    }

    @Transactional
    public void notify(User user, NotificationType type, String title, String message, String link) {
        Notification notification = new Notification();
        notification.setUser(user);
        notification.setType(type);
        notification.setTitle(title);
        notification.setMessage(message);
        notification.setLink(link);
        notificationRepo.save(notification);

        messaging.convertAndSendToUser(user.getEmail(), "/queue/notifications", title);
        if (user.isEmailNotifications()) {
            mailer.send(user.getEmail(), title, message);
        }
    }

    private User findUser(String email) {
        return userRepo.findByEmail(email)
                .orElseThrow(() -> new ApiException(HttpStatus.UNAUTHORIZED, "User not found."));
    }
}