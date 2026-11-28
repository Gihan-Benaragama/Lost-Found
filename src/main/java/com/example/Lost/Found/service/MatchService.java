package com.example.Lost.Found.service;

import com.example.Lost.Found.dto.Geo;
import com.example.Lost.Found.dto.MatchResponse;
import com.example.Lost.Found.entity.Item;
import com.example.Lost.Found.entity.ItemMatch;
import com.example.Lost.Found.entity.Role;
import com.example.Lost.Found.entity.User;
import com.example.Lost.Found.enums.ItemCategory;
import com.example.Lost.Found.enums.ItemStatus;
import com.example.Lost.Found.enums.ItemType;
import com.example.Lost.Found.enums.NotificationType;
import com.example.Lost.Found.exception.ApiException;
import com.example.Lost.Found.repo.ItemMatchRepository;
import com.example.Lost.Found.repo.ItemRepository;
import com.example.Lost.Found.repo.UserRepository;
import java.time.LocalDate;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.PageRequest;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

@Service
@RequiredArgsConstructor
public class MatchService {
    private static final int STORE_AT = 50;
    private static final int NOTIFY_AT = 60;
    private static final int MAX_MATCHES = 5;
    private static final Set<String> STOP = Set.of(
            "the", "and", "for", "with", "this", "that", "was", "were", "has", "have", "had", "are", "its",
            "from", "near", "left", "found", "lost", "there", "some", "very", "not", "you", "your", "into",
            "about", "been", "they", "them", "then", "when", "where", "which", "while", "also", "one");

    private final ItemRepository itemRepo;
    private final ItemMatchRepository matchRepo;
    private final UserRepository userRepo;
    private final NotificationService notifications;

    private record Scored(Item other, int score, String reasons) {}

    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public void refresh(Long itemId) {
        Item item = itemRepo.findById(itemId).orElse(null);
        if (item == null) return;

        List<ItemMatch> existing = matchRepo.findAllFor(item);
        Map<Long, ItemMatch> byOther = new HashMap<>();
        for (ItemMatch m : existing) byOther.put(otherOf(m, item).getId(), m);

        List<Scored> top = item.getStatus() == ItemStatus.OPEN ? findTop(item) : List.of();
        Set<Long> keep = top.stream().map(s -> s.other().getId()).collect(Collectors.toSet());

        for (ItemMatch m : existing) {
            if (!keep.contains(otherOf(m, item).getId())) matchRepo.delete(m);   // no longer a match
        }

        boolean itemIsLost = item.getType() == ItemType.LOST;
        for (Scored s : top) {
            ItemMatch m = byOther.get(s.other().getId());
            if (m != null) {                       // already known: update quietly, no new notification
                m.setScore(s.score());
                m.setReasons(s.reasons());
                continue;
            }
            ItemMatch created = new ItemMatch();
            created.setLostItem(itemIsLost ? item : s.other());
            created.setFoundItem(itemIsLost ? s.other() : item);
            created.setScore(s.score());
            created.setReasons(s.reasons());
            matchRepo.save(created);

            if (s.score() >= NOTIFY_AT) notifyOwner(item, s.other());
        }
    }

    @Transactional(readOnly = true)
    public List<MatchResponse> forItem(String email, Long itemId) {
        User me = userRepo.findByEmail(email)
                .orElseThrow(() -> new ApiException(HttpStatus.UNAUTHORIZED, "User not found"));
        Item item = itemRepo.findById(itemId)
                .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "Item not found"));
        boolean owner = item.getPostedBy().getId().equals(me.getId());
        if (!owner && me.getRole() != Role.ADMIN) {
            throw new ApiException(HttpStatus.FORBIDDEN, "You can only see matches for your own posts.");
        }
        return matchRepo.findAllFor(item).stream()
                .filter(m -> otherOf(m, item).getStatus() == ItemStatus.OPEN)
                .sorted(Comparator.comparingInt(ItemMatch::getScore).reversed())
                .limit(10)
                .map(m -> MatchResponse.of(m, otherOf(m, item)))
                .toList();
    }

    // ---------- scoring ----------

    private List<Scored> findTop(Item item) {
        ItemType otherType = item.getType() == ItemType.LOST ? ItemType.FOUND : ItemType.LOST;
        LocalDate d = item.getEventDate();
        List<Item> pool = itemRepo.findMatchCandidates(otherType, ItemStatus.OPEN,
                item.getPostedBy().getId(), d.minusDays(60), d.plusDays(60), PageRequest.of(0, 200));

        List<Scored> out = new ArrayList<>();
        for (Item other : pool) {
            Item lost = item.getType() == ItemType.LOST ? item : other;
            Item found = item.getType() == ItemType.FOUND ? item : other;
            Scored s = score(lost, found, other);
            if (s != null) out.add(s);
        }
        out.sort(Comparator.comparingInt(Scored::score).reversed());
        return out.size() > MAX_MATCHES ? new ArrayList<>(out.subList(0, MAX_MATCHES)) : out;
    }

    private Scored score(Item lost, Item found, Item other) {
        List<String> why = new ArrayList<>();
        int points;

        // 1. category (30)
        if (lost.getCategory() == found.getCategory()) {
            points = 30;
            why.add("Same category");
        } else if (lost.getCategory() == ItemCategory.OTHER || found.getCategory() == ItemCategory.OTHER) {
            points = 10;
        } else {
            return null;
        }

        // 2. date (15): an item cannot be found before it was lost
        long days = ChronoUnit.DAYS.between(lost.getEventDate(), found.getEventDate());
        if (days < -1) return null;
        if (days <= 2) {
            points += 15;
            why.add(days <= 0 ? "Around the same day" : "Found " + days + (days == 1 ? " day" : " days") + " after it was lost");
        } else if (days <= 7) {
            points += 10;
            why.add("Found " + days + " days after it was lost");
        } else if (days <= 30) {
            points += 5;
        }

        // 3. keywords (40), and at least one shared word is required
        Set<String> shared = tokens(lost.getTitle(), lost.getDescription());
        shared.retainAll(tokens(found.getTitle(), found.getDescription()));
        if (shared.isEmpty()) return null;
        points += Math.min(40, shared.size() * 10);
        why.add("Both mention " + shared.stream().sorted().limit(3).collect(Collectors.joining(", ")));

        // 4. place (15)
        int place;
        if (lost.getLatitude() != null && found.getLatitude() != null) {
            int m = Geo.meters(lost.getLatitude(), lost.getLongitude(), found.getLatitude(), found.getLongitude());
            place = m <= 150 ? 15 : m <= 500 ? 10 : m <= 1500 ? 5 : 0;
            if (place > 0) why.add(m + " m apart");
        } else {
            Set<String> words = tokens(lost.getLocationText());
            words.retainAll(tokens(found.getLocationText()));
            place = words.size() >= 2 ? 15 : words.size() == 1 ? 10 : 0;
            if (place > 0) why.add("Similar place");
        }
        points += place;

        if (points < STORE_AT) return null;
        return new Scored(other, Math.min(points, 100), String.join(" | ", why));
    }

    private static Set<String> tokens(String... texts) {
        Set<String> out = new HashSet<>();
        for (String t : texts) {
            if (t == null) continue;
            for (String w : t.toLowerCase().split("[^\\p{L}\\p{Nd}]+")) {
                if (w.length() >= 3 && !STOP.contains(w)) out.add(w);
            }
        }
        return out;
    }

    private static Item otherOf(ItemMatch m, Item item) {
        return m.getLostItem().getId().equals(item.getId()) ? m.getFoundItem() : m.getLostItem();
    }

    // the owner of the EXISTING post is told about the new one
    private void notifyOwner(Item fresh, Item existing) {
        String text = fresh.getType() == ItemType.FOUND
                ? "Someone found “" + fresh.getTitle() + "” that could be yours."
                : "Someone reported “" + fresh.getTitle() + "” as lost. It could belong to the item you found.";
        notifications.notify(existing.getPostedBy(), NotificationType.MATCH,
                "New possible match for “" + existing.getTitle() + "”", text, "/items/" + existing.getId());
    }
}