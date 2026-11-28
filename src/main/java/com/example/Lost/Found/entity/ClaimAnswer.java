package com.example.Lost.Found.entity;

import jakarta.persistence.*;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

@Entity
@Table(name = "claim_answers")
@Getter
@Setter
@NoArgsConstructor
public class ClaimAnswer {
    @Id @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    private Claim claim;

    // snapshots, so editing the questions later never changes an existing claim
    @Column(nullable = false, length = 200) private String question;
    @Column(nullable = false, length = 200) private String expected;
    @Column(nullable = false, length = 300) private String answer;
}
