package com.example.Lost.Found.dto;

import com.example.Lost.Found.entity.Claim;
import com.example.Lost.Found.entity.ClaimAnswer;
import com.example.Lost.Found.entity.ClaimEvent;
import com.example.Lost.Found.entity.ClaimProof;
import com.example.Lost.Found.entity.Role;
import com.example.Lost.Found.entity.User;
import com.example.Lost.Found.enums.ClaimAction;
import com.example.Lost.Found.enums.ClaimStatus;
import com.example.Lost.Found.entity.ContactPreference;

import java.time.Instant;
import java.util.List;

public record ClaimResponse(
        Long id, Long itemId, String itemTitle, ClaimStatus status, String message, String decisionNote,
        String otherPartyName, String otherPartyContact,
        boolean mine, boolean canReview, boolean canConfirm, boolean iConfirmed, boolean otherConfirmed,
        List<AnswerView> answers, List<ProofView> proofs, List<EventView> events, Instant createdAt) {

    public record AnswerView(String question, String answer, String expected) {}
    public record ProofView(Long id, String url) {}
    public record EventView(ClaimAction action, String actorName, String note, Instant at) {}

    public static ClaimResponse from(Claim c, User viewer) {
        User finder = c.getItem().getPostedBy();
        boolean isClaimer = c.getClaimer().getId().equals(viewer.getId());
        boolean isFinder = finder.getId().equals(viewer.getId());
        boolean isAdmin = viewer.getRole() == Role.ADMIN;
        boolean reviewer = (isFinder || isAdmin) && !isClaimer;

        boolean iConfirmed = isClaimer ? c.isClaimerConfirmed() : (isFinder && c.isFinderConfirmed());
        boolean otherConfirmed = isClaimer ? c.isFinderConfirmed() : c.isClaimerConfirmed();
        boolean canConfirm = c.getStatus() == ClaimStatus.APPROVED && (isClaimer || isFinder) && !iConfirmed;

        // contact details appear only after approval
        boolean shareContact = c.getStatus() == ClaimStatus.APPROVED || c.getStatus() == ClaimStatus.COMPLETED;
        User other = isClaimer ? finder : c.getClaimer();

        return new ClaimResponse(
                c.getId(), c.getItem().getId(), c.getItem().getTitle(), c.getStatus(), c.getMessage(), c.getDecisionNote(),
                other.getFullName(), shareContact ? contact(other) : null,
                isClaimer, reviewer && c.getStatus() == ClaimStatus.PENDING, canConfirm, iConfirmed, otherConfirmed,
                c.getAnswers().stream()
                        .map(a -> new AnswerView(a.getQuestion(), a.getAnswer(), reviewer ? a.getExpected() : null)).toList(),
                c.getProofs().stream()
                        .map(p -> new ProofView(p.getId(), "/claims/" + c.getId() + "/proofs/" + p.getId())).toList(),
                c.getEvents().stream()
                        .map(e -> new EventView(e.getAction(), e.getActor() == null ? "System" : e.getActor().getFullName(),
                                e.getNote(), e.getCreatedAt())).toList(),
                c.getCreatedAt());
    }

    private static String contact(User u) {
        if (u.getContactPreference() == ContactPreference.PHONE && u.getPhone() != null && !u.getPhone().isBlank()) {
            return "Phone: " + u.getPhone();
        }
        return "Email: " + u.getEmail();   // in-app chat arrives in Segment 7, so email is the fallback
    }
}
