package com.example.Lost.Found.entity;

import jakarta.persistence.*;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

@Entity
@Table(name = "verification_questions")
@Getter
@Setter
@NoArgsConstructor
public class VerificationQuestion {
    @Id @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    private Item item;

    @Column(nullable = false, length = 200)
    private String question;

    @Column(nullable = false, length = 200)
    private String expectedAnswer;

    private int sortOrder;
}