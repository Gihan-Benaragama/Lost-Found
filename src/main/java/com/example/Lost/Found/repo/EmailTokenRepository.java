package com.example.Lost.Found.repo;

import com.example.Lost.Found.entity.EmailToken;
import com.example.Lost.Found.entity.TokenType;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;

public interface EmailTokenRepository extends JpaRepository<EmailToken, Long> {
    Optional<EmailToken> findByTokenAndType(String token, TokenType type);
}