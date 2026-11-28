package com.example.Lost.Found.service;

import com.example.Lost.Found.dto.ChangePasswordRequest;
import com.example.Lost.Found.dto.ProfileResponse;
import com.example.Lost.Found.dto.UpdateProfileRequest;
import com.example.Lost.Found.entity.Role;
import com.example.Lost.Found.entity.User;
import com.example.Lost.Found.exception.ApiException;
import com.example.Lost.Found.repo.RefreshTokenRepository;
import com.example.Lost.Found.repo.UserRepository;
import java.util.List;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@RequiredArgsConstructor
public class UserService {
    private final UserRepository userRepo;
    private final RefreshTokenRepository refreshRepo;
    private final PasswordEncoder encoder;

    public User getByEmail(String email) {
        return userRepo.findByEmail(email)
                .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "User not found"));
    }

    @Transactional
    public ProfileResponse updateProfile(String email, UpdateProfileRequest r) {
        User u = getByEmail(email);
        u.setFullName(r.fullName());
        u.setFaculty(r.faculty());
        u.setBatch(r.batch());
        u.setPhone(r.phone());
        if (r.contactPreference() != null) u.setContactPreference(r.contactPreference());
        return ProfileResponse.from(u);
    }

    @Transactional
    public void changePassword(String email, ChangePasswordRequest r) {
        User u = getByEmail(email);
        if (!encoder.matches(r.currentPassword(), u.getPassword())) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "Current password is incorrect");
        }
        u.setPassword(encoder.encode(r.newPassword()));
        refreshRepo.revokeAllByUser(u);
    }

    public List<ProfileResponse> listAll() {
        return userRepo.findAll().stream().map(ProfileResponse::from).toList();
    }

    @Transactional
    public void setBlocked(Long id, boolean blocked) {
        User u = userRepo.findById(id)
                .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "User not found"));
        if (u.getRole() == Role.ADMIN) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "Cannot block an admin");
        }
        u.setBlocked(blocked);
        if (blocked) refreshRepo.revokeAllByUser(u);
    }
}
