package com.example.Lost.Found.auth;

import com.example.Lost.Found.entity.EmailToken;
import com.example.Lost.Found.entity.RefreshToken;
import com.example.Lost.Found.entity.Role;
import com.example.Lost.Found.entity.TokenType;
import com.example.Lost.Found.entity.User;
import com.example.Lost.Found.exception.ApiException;
import com.example.Lost.Found.repo.EmailTokenRepository;
import com.example.Lost.Found.repo.RefreshTokenRepository;
import com.example.Lost.Found.repo.UserRepository;
import com.example.Lost.Found.security.JwtService;
import com.example.Lost.Found.service.EmailService;
import com.example.Lost.Found.dto.AuthResponse;
import com.example.Lost.Found.dto.ForgotPasswordRequest;
import com.example.Lost.Found.dto.LoginRequest;
import com.example.Lost.Found.dto.RegisterRequest;
import com.example.Lost.Found.dto.ResetPasswordRequest;
import java.time.Duration;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.security.authentication.AuthenticationManager;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.beans.factory.annotation.Value;
import lombok.RequiredArgsConstructor;

@Service
@RequiredArgsConstructor
public class AuthService {
    private final UserRepository userRepo;
    private final EmailTokenRepository emailTokenRepo;
    private final RefreshTokenRepository refreshRepo;
    private final PasswordEncoder encoder;
    private final AuthenticationManager authManager;
    private final JwtService jwt;
    private final EmailService mail;

    @Value("${app.jwt.refresh-expiration-days}") private long refreshDays;

    @Transactional
    public void register(RegisterRequest r) {
        String email = r.email().toLowerCase().trim();
        if (userRepo.existsByEmail(email)) {
            throw new ApiException(HttpStatus.CONFLICT, "Email already registered");
        }
        User u = new User();
        u.setFullName(r.fullName());
        u.setEmail(email);
        u.setPassword(encoder.encode(r.password()));
        u.setFaculty(r.faculty());
        u.setBatch(r.batch());
        u.setRole(Role.STUDENT);   // public registration is always STUDENT
        userRepo.save(u);

        String token = createEmailToken(u, TokenType.VERIFY_EMAIL, Duration.ofHours(24));
        mail.sendVerification(email, token);
    }

    @Transactional
    public void verifyEmail(String token) {
        EmailToken t = validToken(token, TokenType.VERIFY_EMAIL);
        t.getUser().setEmailVerified(true);
        t.setUsed(true);
    }

    @Transactional
    public AuthResponse login(LoginRequest r) {
        String email = r.email().toLowerCase().trim();
        authManager.authenticate(new UsernamePasswordAuthenticationToken(email, r.password()));
        User u = userRepo.findByEmail(email).orElseThrow();
        return issueTokens(u);
    }

    @Transactional
    public AuthResponse refresh(String token) {
        RefreshToken rt = refreshRepo.findByToken(token)
                .orElseThrow(() -> new ApiException(HttpStatus.UNAUTHORIZED, "Invalid refresh token"));
        if (rt.isRevoked() || rt.getExpiresAt().isBefore(Instant.now())) {
            throw new ApiException(HttpStatus.UNAUTHORIZED, "Refresh token expired or revoked");
        }
        User u = rt.getUser();
        if (u.isBlocked()) {
            throw new ApiException(HttpStatus.FORBIDDEN, "Your account has been blocked");
        }
        rt.setRevoked(true);           // rotation: old token cannot be reused
        return issueTokens(u);
    }

    @Transactional
    public void logout(String token) {
        refreshRepo.findByToken(token).ifPresent(rt -> rt.setRevoked(true));
    }

    @Transactional
    public void forgotPassword(String emailRaw) {
        // always succeed silently so attackers can't discover which emails exist
        userRepo.findByEmail(emailRaw.toLowerCase().trim()).ifPresent(u -> {
            String token = createEmailToken(u, TokenType.RESET_PASSWORD, Duration.ofHours(1));
            mail.sendPasswordReset(u.getEmail(), token);
        });
    }

    @Transactional
    public void resetPassword(ResetPasswordRequest r) {
        EmailToken t = validToken(r.token(), TokenType.RESET_PASSWORD);
        User u = t.getUser();
        u.setPassword(encoder.encode(r.newPassword()));
        t.setUsed(true);
        refreshRepo.revokeAllByUser(u);   // log out everywhere
    }

    // ---------- helpers ----------

    private AuthResponse issueTokens(User u) {
        RefreshToken rt = new RefreshToken();
        rt.setToken(UUID.randomUUID().toString());
        rt.setUser(u);
        rt.setExpiresAt(Instant.now().plus(refreshDays, ChronoUnit.DAYS));
        refreshRepo.save(rt);
        return new AuthResponse(jwt.generateAccessToken(u), rt.getToken(), "Bearer");
    }

    private String createEmailToken(User u, TokenType type, Duration validFor) {
        EmailToken t = new EmailToken();
        t.setToken(UUID.randomUUID().toString());
        t.setUser(u);
        t.setType(type);
        t.setExpiresAt(Instant.now().plus(validFor));
        emailTokenRepo.save(t);
        return t.getToken();
    }

    private EmailToken validToken(String token, TokenType type) {
        EmailToken t = emailTokenRepo.findByTokenAndType(token, type)
                .orElseThrow(() -> new ApiException(HttpStatus.BAD_REQUEST, "Invalid token"));
        if (t.isUsed() || t.getExpiresAt().isBefore(Instant.now())) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "Token expired or already used");
        }
        return t;
    }
}