package com.example.Lost.Found.entity;

import jakarta.persistence.*;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

@Entity
@Table(name = "claim_proofs")
@Getter
@Setter
@NoArgsConstructor
public class ClaimProof {
    @Id @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    private Claim claim;

    @Column(nullable = false)
    private String fileName;
}
