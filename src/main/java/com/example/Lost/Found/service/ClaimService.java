package com.example.Lost.Found.service;

import com.example.Lost.Found.dto.AnswerInput;
import com.example.Lost.Found.dto.ClaimResponse;
import com.example.Lost.Found.dto.QuestionRef;
import com.example.Lost.Found.dto.SubmitClaimRequest;
import com.example.Lost.Found.entity.*;
import com.example.Lost.Found.enums.*;
import com.example.Lost.Found.exception.ApiException;
import com.example.Lost.Found.repo.ClaimRepository;
import com.example.Lost.Found.repo.ItemRepository;
import com.example.Lost.Found.repo.UserRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.core.io.ByteArrayResource;
import org.springframework.core.io.Resource;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.multipart.MultipartFile;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

@Service
@RequiredArgsConstructor
public class ClaimService {
    private static final int MAX_ATTEMPTS = 3;
    private static final int MAX_PROOFS = 2;
    private static final List<ClaimStatus> OPEN_CLAIMS = List.of(ClaimStatus.PENDING, ClaimStatus.APPROVED);

    private final ClaimRepository claimRepo;
    private final ItemRepository itemRepo;
    private final UserRepository userRepo;
    private final FileStorageService storage;

    // ---------- reading ----------

    @Transactional(readOnly = true)
    public List<QuestionRef> questions(String email, Long itemId) {
        User me = user(email);
        Item item = itemRepo.findById(itemId)
                .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "Item not found"));
        assertClaimable(item, me);
        return item.getQuestions().stream().map(q -> new QuestionRef(q.getId(), q.getQuestion())).toList();
    }

    @Transactional(readOnly = true)
    public List<ClaimResponse> mine(String email, Long itemId) {
        User me = user(email);
        List<Claim> list = itemId == null
                ? claimRepo.findByClaimerOrderByCreatedAtDesc(me)
                : claimRepo.findByClaimerAndItemIdOrderByCreatedAtDesc(me, itemId);
        return list.stream().map(c -> ClaimResponse.from(c, me)).toList();
    }

    @Transactional(readOnly = true)
    public List<ClaimResponse> inbox(String email) {
        User me = user(email);
        List<Claim> list = me.getRole() == Role.ADMIN
                ? claimRepo.findByStatusInOrderByCreatedAtDesc(OPEN_CLAIMS)
                : claimRepo.findByItem_PostedByAndStatusInOrderByCreatedAtDesc(me, OPEN_CLAIMS);
        return list.stream().map(c -> ClaimResponse.from(c, me)).toList();
    }

    @Transactional(readOnly = true)
    public long pendingCount(String email) {
        User me = user(email);
        return me.getRole() == Role.ADMIN
                ? claimRepo.countByStatus(ClaimStatus.PENDING)
                : claimRepo.countByItem_PostedByAndStatus(me, ClaimStatus.PENDING);
    }

    @Transactional(readOnly = true)
    public ClaimResponse get(String email, Long id) {
        User me = user(email);
        Claim c = find(id);
        assertCanView(c, me);
        return ClaimResponse.from(c, me);
    }

    @Transactional(readOnly = true)
    public Resource proof(String email, Long claimId, Long proofId) {
        User me = user(email);
        Claim c = find(claimId);
        assertCanView(c, me);
        ClaimProof p = c.getProofs().stream().filter(x -> x.getId().equals(proofId)).findFirst()
                .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "Photo not found"));
        StoredFile file = storage.loadPrivate(p.getFileName());
        return new ByteArrayResource(file.getData()) {
            @Override
            public String getFilename() {
                return file.getName();
            }
        };
    }

    // ---------- claiming ----------

    @Transactional
    public ClaimResponse submit(String email, Long itemId, SubmitClaimRequest r, List<MultipartFile> files) {
        User me = user(email);
        Item item = lockItem(itemId);
        assertClaimable(item, me);

        List<Claim> previous = claimRepo.findByItemAndClaimerOrderByCreatedAtDesc(item, me);
        if (previous.stream().anyMatch(c -> OPEN_CLAIMS.contains(c.getStatus()))) {
            throw conflict("You already have an active claim on this item.");
        }
        if (previous.size() >= MAX_ATTEMPTS) {
            throw conflict("You have used all 3 attempts for this item.");
        }

        Map<Long, String> given = new HashMap<>();
        for (AnswerInput a : r.answers()) given.put(a.questionId(), a.answer().trim());
        List<VerificationQuestion> qs = item.getQuestions();
        boolean matches = given.size() == qs.size()
                && qs.stream().allMatch(q -> given.containsKey(q.getId()) && !given.get(q.getId()).isEmpty());
        if (!matches) {
            throw conflict("The questions changed or an answer is missing. Reload the page and answer every question.");
        }

        List<MultipartFile> proofs = files == null ? List.of() : files.stream().filter(f -> !f.isEmpty()).toList();
        if (proofs.size() > MAX_PROOFS) throw bad("You can attach up to 2 proof photos.");

        Claim c = new Claim();
        c.setItem(item);
        c.setClaimer(me);
        c.setMessage(blankToNull(r.message()));
        for (VerificationQuestion q : qs) {
            ClaimAnswer a = new ClaimAnswer();
            a.setClaim(c);
            a.setQuestion(q.getQuestion());
            a.setExpected(q.getExpectedAnswer());
            a.setAnswer(given.get(q.getId()));
            c.getAnswers().add(a);
        }

        List<String> saved = new ArrayList<>();
        try {
            for (MultipartFile f : proofs) {
                String name = storage.storePrivate(f);
                saved.add(name);
                ClaimProof p = new ClaimProof();
                p.setClaim(c);
                p.setFileName(name);
                c.getProofs().add(p);
            }
            log(c, me, ClaimAction.SUBMITTED, null);
            claimRepo.save(c);
        } catch (RuntimeException e) {
            saved.forEach(storage::deletePrivate);
            throw e;
        }
        tell(item.getPostedBy(), NotificationType.CLAIM_RECEIVED, "New claim on “" + item.getTitle() + "”",
                me.getFullName() + " says this item is theirs. Review their answers.", c);
        return ClaimResponse.from(c, me);
    }

    // ---------- reviewing ----------

    @Transactional
    public ClaimResponse approve(String email, Long id) {
        User me = user(email);
        Claim c = lockAndLoad(id);
        assertReviewer(c, me);
        if (c.getStatus() != ClaimStatus.PENDING) throw conflict("Only pending claims can be approved.");
        Item item = c.getItem();
        if (item.getStatus() != ItemStatus.OPEN) throw conflict("This item is no longer open.");

        c.setStatus(ClaimStatus.APPROVED);
        item.setStatus(ItemStatus.CLAIMED);
        log(c, me, ClaimAction.APPROVED, null);

        for (Claim other : claimRepo.findByItemAndStatus(item, ClaimStatus.PENDING)) {
            if (other.getId().equals(c.getId())) continue;
            other.setStatus(ClaimStatus.REJECTED);
            other.setDecisionNote("Another claim for this item was approved.");
            log(other, null, ClaimAction.AUTO_REJECTED, "Another claim for this item was approved.");
            tell(c.getClaimer(), NotificationType.CLAIM_APPROVED, "Your claim was approved",
                    "The finder approved your claim on “" + item.getTitle() + "”. You can now see their contact details.", c);
        }
        tell(c.getClaimer(), NotificationType.CLAIM_APPROVED, "Your claim was approved",
                "The finder approved your claim on “" + item.getTitle() + "”. You can now see their contact details.", c);

        return ClaimResponse.from(c, me);
    }

    @Transactional
    public ClaimResponse reject(String email, Long id, String reason) {
        User me = user(email);
        Claim c = lockAndLoad(id);
        assertReviewer(c, me);
        if (c.getStatus() != ClaimStatus.PENDING) throw conflict("Only pending claims can be rejected.");
        String note = blankToNull(reason);
        c.setStatus(ClaimStatus.REJECTED);
        c.setDecisionNote(note);
        log(c, me, ClaimAction.REJECTED, note);
        tell(c.getClaimer(), NotificationType.CLAIM_REJECTED, "Your claim was rejected",
                note != null ? note : "The finder rejected your claim on “" + c.getItem().getTitle() + "”.", c);
        return ClaimResponse.from(c, me);
    }

    @Transactional
    public ClaimResponse revoke(String email, Long id, String reason) {
        User me = user(email);
        Claim c = lockAndLoad(id);
        assertReviewer(c, me);
        if (c.getStatus() != ClaimStatus.APPROVED) throw conflict("Only an approved claim can be withdrawn.");
        String note = blankToNull(reason);
        c.setStatus(ClaimStatus.REVOKED);
        c.setDecisionNote(note);
        reopen(c.getItem());
        log(c, me, ClaimAction.REVOKED, note);
        tell(c.getItem().getPostedBy(), NotificationType.CLAIM_CANCELLED, "Claim cancelled",
                me.getFullName() + " cancelled their claim on “" + c.getItem().getTitle() + "”.", c);
        return ClaimResponse.from(c, me);
    }

    // ---------- the claimer ----------

    @Transactional
    public ClaimResponse cancel(String email, Long id) {
        User me = user(email);
        Claim c = lockAndLoad(id);
        if (!c.getClaimer().getId().equals(me.getId())) {
            throw new ApiException(HttpStatus.FORBIDDEN, "Only the person who made the claim can cancel it.");
        }
        if (!OPEN_CLAIMS.contains(c.getStatus())) throw conflict("This claim can no longer be cancelled.");
        boolean wasApproved = c.getStatus() == ClaimStatus.APPROVED;
        c.setStatus(ClaimStatus.CANCELLED);
        if (wasApproved) reopen(c.getItem());
        log(c, me, ClaimAction.CANCELLED, null);
        return ClaimResponse.from(c, me);
    }

    // ---------- handover ----------

    @Transactional
    public ClaimResponse confirmHandover(String email, Long id) {
        User me = user(email);
        Claim c = lockAndLoad(id);
        if (c.getStatus() != ClaimStatus.APPROVED) {
            throw conflict("Handover can only be confirmed on an approved claim.");
        }
        boolean isClaimer = c.getClaimer().getId().equals(me.getId());
        boolean isFinder = c.getItem().getPostedBy().getId().equals(me.getId());
        if (!isClaimer && !isFinder) {
            throw new ApiException(HttpStatus.FORBIDDEN, "Only the finder or the claimer can confirm the handover.");
        }

        boolean justConfirmed = false;
        if (isClaimer && !c.isClaimerConfirmed()) {
            c.setClaimerConfirmed(true);
            log(c, me, ClaimAction.CLAIMER_CONFIRMED, null);
            justConfirmed = true;
        } else if (isFinder && !c.isFinderConfirmed()) {
            c.setFinderConfirmed(true);
            log(c, me, ClaimAction.FINDER_CONFIRMED, null);
            justConfirmed = true;
        }

        Item item = c.getItem();
        if (c.isClaimerConfirmed() && c.isFinderConfirmed()) {
            c.setStatus(ClaimStatus.COMPLETED);
            item.setStatus(ItemStatus.RETURNED);
            log(c, null, ClaimAction.COMPLETED, null);
            String text = "“" + item.getTitle() + "” was handed over. Thank you!";
            tell(c.getClaimer(), NotificationType.RETURNED, "Item returned", text, c);
            tell(item.getPostedBy(), NotificationType.RETURNED, "Item returned", text, c);
        } else if (justConfirmed) {
            User other = isClaimer ? item.getPostedBy() : c.getClaimer();
            tell(other, NotificationType.HANDOVER, me.getFullName() + " confirmed the handover",
                    "Please confirm too once you have met.", c);
        }
        return ClaimResponse.from(c, me);
    }
    // ---------- helpers ----------

    // Lock the item row FIRST, then read the claim, so two people can never change the same item at once.
    private Claim lockAndLoad(Long claimId) {
        Long itemId = claimRepo.findItemIdById(claimId)
                .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "Claim not found"));
        lockItem(itemId);
        return find(claimId);
    }

    private Item lockItem(Long itemId) {
        return itemRepo.findByIdForUpdate(itemId)
                .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "Item not found"));
    }

    private Claim find(Long id) {
        return claimRepo.findById(id)
                .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "Claim not found"));
    }

    private User user(String email) {
        return userRepo.findByEmail(email)
                .orElseThrow(() -> new ApiException(HttpStatus.UNAUTHORIZED, "User not found"));
    }

    private void assertClaimable(Item item, User me) {
        if (item.getType() != ItemType.FOUND) throw bad("Only found items can be claimed.");
        if (item.getPostedBy().getId().equals(me.getId())) {
            throw new ApiException(HttpStatus.FORBIDDEN, "You cannot claim an item you reported yourself.");
        }
        if (item.getStatus() != ItemStatus.OPEN) throw conflict("This item is no longer open for claims.");
        if (item.getQuestions().isEmpty()) {
            throw conflict("The finder has not added verification questions yet, so this item cannot be claimed.");
        }
    }

    private void assertReviewer(Claim c, User me) {
        boolean finder = c.getItem().getPostedBy().getId().equals(me.getId());
        boolean admin = me.getRole() == Role.ADMIN;
        boolean ownClaim = c.getClaimer().getId().equals(me.getId());
        if (ownClaim || !(finder || admin)) {
            throw new ApiException(HttpStatus.FORBIDDEN, "Only the finder or an admin can review this claim.");
        }
    }

    private void assertCanView(Claim c, User me) {
        boolean ok = c.getClaimer().getId().equals(me.getId())
                || c.getItem().getPostedBy().getId().equals(me.getId())
                || me.getRole() == Role.ADMIN;
        if (!ok) throw new ApiException(HttpStatus.FORBIDDEN, "You cannot view this claim.");
    }

    private void reopen(Item item) {
        if (item.getStatus() == ItemStatus.CLAIMED) item.setStatus(ItemStatus.OPEN);
    }

    private void log(Claim c, User actor, ClaimAction action, String note) {
        c.getEvents().add(ClaimEvent.of(c, actor, action, note));
    }

    private String blankToNull(String s) { return (s == null || s.isBlank()) ? null : s.trim(); }
    private ApiException bad(String m) { return new ApiException(HttpStatus.BAD_REQUEST, m); }
    private ApiException conflict(String m) { return new ApiException(HttpStatus.CONFLICT, m); }
    private final NotificationService notifications;

    private void tell(User to, NotificationType type, String title, String message, Claim c) {
        notifications.notify(to, type, title, message, "/claims/" + c.getId());
    }
}