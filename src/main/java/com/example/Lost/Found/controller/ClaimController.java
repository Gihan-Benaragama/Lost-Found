package com.example.Lost.Found.controller;

import com.example.Lost.Found.dto.QuestionRef;
import com.example.Lost.Found.dto.RejectRequest;
import com.example.Lost.Found.dto.SubmitClaimRequest;
import com.example.Lost.Found.dto.ClaimResponse;
import com.example.Lost.Found.service.ClaimService;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.core.io.Resource;
import org.springframework.http.CacheControl;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.userdetails.UserDetails;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.multipart.MultipartFile;

import java.util.List;
import java.util.Map;

@RestController
@RequestMapping("/api")
@RequiredArgsConstructor
public class ClaimController {
    private final ClaimService claims;

    @GetMapping("/items/{itemId}/claim-questions")
    public List<QuestionRef> questions(@AuthenticationPrincipal UserDetails me, @PathVariable Long itemId) {
        return claims.questions(me.getUsername(), itemId);
    }

    @PostMapping(value = "/items/{itemId}/claims", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    public ResponseEntity<ClaimResponse> submit(
            @AuthenticationPrincipal UserDetails me, @PathVariable Long itemId,
            @Valid @RequestPart("data") SubmitClaimRequest data,
            @RequestPart(value = "proofs", required = false) List<MultipartFile> proofs) {
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(claims.submit(me.getUsername(), itemId, data, proofs));
    }

    @GetMapping("/claims/mine")
    public List<ClaimResponse> mine(@AuthenticationPrincipal UserDetails me,
                                    @RequestParam(required = false) Long itemId) {
        return claims.mine(me.getUsername(), itemId);
    }

    @GetMapping("/claims/inbox")
    public List<ClaimResponse> inbox(@AuthenticationPrincipal UserDetails me) {
        return claims.inbox(me.getUsername());
    }

    @GetMapping("/claims/inbox/count")
    public Map<String, Long> inboxCount(@AuthenticationPrincipal UserDetails me) {
        return Map.of("count", claims.pendingCount(me.getUsername()));
    }

    @GetMapping("/claims/{id}")
    public ClaimResponse get(@AuthenticationPrincipal UserDetails me, @PathVariable Long id) {
        return claims.get(me.getUsername(), id);
    }

    @PostMapping("/claims/{id}/approve")
    public ClaimResponse approve(@AuthenticationPrincipal UserDetails me, @PathVariable Long id) {
        return claims.approve(me.getUsername(), id);
    }

    @PostMapping("/claims/{id}/reject")
    public ClaimResponse reject(@AuthenticationPrincipal UserDetails me, @PathVariable Long id,
                                @Valid @RequestBody(required = false) RejectRequest body) {
        return claims.reject(me.getUsername(), id, body == null ? null : body.reason());
    }

    @PostMapping("/claims/{id}/revoke")
    public ClaimResponse revoke(@AuthenticationPrincipal UserDetails me, @PathVariable Long id,
                                @Valid @RequestBody(required = false) RejectRequest body) {
        return claims.revoke(me.getUsername(), id, body == null ? null : body.reason());
    }

    @PostMapping("/claims/{id}/cancel")
    public ClaimResponse cancel(@AuthenticationPrincipal UserDetails me, @PathVariable Long id) {
        return claims.cancel(me.getUsername(), id);
    }

    @PostMapping("/claims/{id}/confirm-handover")
    public ClaimResponse confirm(@AuthenticationPrincipal UserDetails me, @PathVariable Long id) {
        return claims.confirmHandover(me.getUsername(), id);
    }

    // proof photos are private: only the claimer, the finder and admins can open them
    @GetMapping("/claims/{id}/proofs/{proofId}")
    public ResponseEntity<Resource> proof(@AuthenticationPrincipal UserDetails me,
                                          @PathVariable Long id, @PathVariable Long proofId) {
        Resource file = claims.proof(me.getUsername(), id, proofId);
        String name = file.getFilename();
        MediaType type = name.endsWith(".png") ? MediaType.IMAGE_PNG
                : name.endsWith(".webp") ? MediaType.parseMediaType("image/webp")
                : MediaType.IMAGE_JPEG;
        return ResponseEntity.ok().contentType(type).cacheControl(CacheControl.noStore()).body(file);
    }
}
