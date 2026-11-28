package com.example.Lost.Found.entity;

import jakarta.persistence.*;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;
import java.time.Instant;

@Entity
@Table(name = "users")
@Getter @Setter @NoArgsConstructor
public class User {
    @Id @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false)
    private String fullName;

    @Column(nullable = false, unique = true)
    private String email;

    @Column(nullable = false)
    private String password;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false)
    private Role role = Role.STUDENT;

    private String faculty;
    private String batch;
    private String phone;

    @Enumerated(EnumType.STRING)
    private ContactPreference contactPreference = ContactPreference.EMAIL;

    private boolean emailVerified = false;
    private boolean blocked = false;
    private Instant createdAt = Instant.now();

    @Column(nullable = false, columnDefinition = "boolean default true")
    private boolean emailNotifications = true;
}