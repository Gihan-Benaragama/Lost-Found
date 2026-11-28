package com.example.Lost.Found.service;

import lombok.RequiredArgsConstructor;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.MediaType;
import org.springframework.http.client.SimpleClientHttpRequestFactory;
import org.springframework.mail.SimpleMailMessage;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.stereotype.Service;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.web.client.RestClient;

import java.time.Duration;
import java.util.List;
import java.util.Map;

@Service
@RequiredArgsConstructor
public class EmailService {
    private static final Logger log = LoggerFactory.getLogger(EmailService.class);

    private final JavaMailSender mailSender;
    private final RestClient http = RestClient.builder().requestFactory(timeouts()).build();

    @Value("${app.frontend-url}") private String frontendUrl;
    @Value("${spring.mail.username:no-reply@localhost}") private String smtpFrom;
    @Value("${app.mail.console:false}") private boolean consoleMail;
    @Value("${app.mail.brevo-api-key:}") private String brevoKey;
    @Value("${app.mail.from:}") private String brevoFrom;

    public void sendVerification(String to, String token) {
        send(to, "Verify your email",
                "Welcome to Campus Lost & Found!\n\nVerify your email:\n"
                        + frontendUrl + "/verify-email?token=" + token
                        + "\n\nThis link expires in 24 hours.");
    }

    public void sendPasswordReset(String to, String token) {
        send(to, "Reset your password",
                "Reset your password using this link:\n"
                        + frontendUrl + "/reset-password?token=" + token
                        + "\n\nThis link expires in 1 hour. If you didn’t request this, ignore this email.");
    }

    public void sendNotice(String to, String subject, String body) {
        send(to, subject, body);
    }

    private void send(String to, String subject, String body) {
        if (consoleMail) {
            log.info("Local email to {}: {}\n{}", to, subject, body);
            return;
        }
        if (!brevoKey.isBlank()) {
            sendWithBrevo(to, subject, body);
            return;
        }
        SimpleMailMessage m = new SimpleMailMessage();
        m.setFrom(smtpFrom);
        m.setTo(to);
        m.setSubject(subject);
        m.setText(body);
        mailSender.send(m);
    }

    private void sendWithBrevo(String to, String subject, String body) {
        Map<String, Object> payload = Map.of(
                "sender", Map.of("name", "Campus Lost & Found", "email", brevoFrom),
                "to", List.of(Map.of("email", to)),
                "subject", subject,
                "textContent", body);
        http.post()
                .uri("https://api.brevo.com/v3/smtp/email")
                .header("api-key", brevoKey)
                .contentType(MediaType.APPLICATION_JSON)
                .body(payload)
                .retrieve()
                .toBodilessEntity();
    }

    private static SimpleClientHttpRequestFactory timeouts() {
        SimpleClientHttpRequestFactory f = new SimpleClientHttpRequestFactory();
        f.setConnectTimeout(Duration.ofSeconds(5));
        f.setReadTimeout(Duration.ofSeconds(8));
        return f;
    }
}