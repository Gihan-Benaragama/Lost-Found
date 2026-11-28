package com.example.Lost.Found.entity;

import com.example.Lost.Found.enums.ClaimAction;
import jakarta.persistence.*;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.time.Instant;

@Entity
@Table(name = "claim_events")
@Getter @Setter @NoArgsConstructor
public class ClaimEvent {
    @Id @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    private Claim claim;

    @ManyToOne(fetch = FetchType.LAZY)
    private User actor;                 // null = the system

    @Enumerated(EnumType.STRING) @Column(nullable = false)
    private ClaimAction action;

    @Column(length = 500)
    private String note;

    private Instant createdAt = Instant.now();

    public static ClaimEvent of(Claim claim, User actor, ClaimAction action, String note) {
        ClaimEvent e = new ClaimEvent();
        e.setClaim(claim);
        e.setActor(actor);
        e.setAction(action);
        e.setNote(note);
        return e;
    }
}