package com.example.Lost.Found.service;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.scheduling.annotation.Async;
import org.springframework.stereotype.Component;

@Component
@RequiredArgsConstructor
@Slf4j
public class NotificationMailer {
    private final EmailService email;

    @Async
    public void send(String to, String subject, String body) {
        try {
            email.sendNotice(to, subject, body);
        } catch (Exception e) {
            log.warn("Could not email {}: {}", to, e.getMessage());
        }
    }
}
