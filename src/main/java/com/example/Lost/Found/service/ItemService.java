
package com.example.Lost.Found.service;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;

import com.example.Lost.Found.dto.*;
import com.example.Lost.Found.entity.*;
import com.example.Lost.Found.enums.*;
import com.example.Lost.Found.exception.ApiException;
import com.example.Lost.Found.repo.*;
import lombok.RequiredArgsConstructor;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.multipart.MultipartFile;

@Service
@RequiredArgsConstructor
public class ItemService {

    private static final int MAX_IMAGES = 4;

    private final ItemRepository itemRepo;
    private final UserRepository userRepo;
    private final FileStorageService storage;
    private final ClaimRepository claimRepo;

    @Transactional
    public ItemResponse create(String email, ItemRequest r, List<MultipartFile> files) {

        User me = user(email);
        List<MultipartFile> photos = clean(files);

        if (photos.size() > MAX_IMAGES) {
            throw bad("You can upload up to 4 photos.");
        }

        if (r.type() == ItemType.FOUND && photos.isEmpty()) {
            throw bad("Add at least one photo of the item you found.");
        }

        Item item = new Item();
        item.setType(r.type());
        item.setPostedBy(me);
        apply(item, r);
        syncQuestions(item, r.questions());

        List<String> saved = new ArrayList<>();

        try {
            for (MultipartFile f : photos) {
                String name = storage.store(f);
                saved.add(name);
                addImage(item, name);
            }

            itemRepo.save(item);

        } catch (RuntimeException e) {
            saved.forEach(storage::delete);
            throw e;
        }
        events.publishEvent(new ItemChangedEvent(item.getId()));

        return ItemResponse.detail(item, me);
    }

    @Transactional(readOnly = true)
    public ItemResponse get(String email, Long id) {
        return ItemResponse.detail(find(id), user(email));
    }

    @Transactional(readOnly = true)
    public PageResponse<ItemResponse> search(
            String email,
            String q,
            ItemType type,
            ItemCategory category,
            LocalDate from,
            LocalDate to,
            Double lat,
            Double lng,
            Integer radius,
            String sort,
            int page,
            int size) {

        User me = user(email);

        if (from != null && to != null && from.isAfter(to)) {
            throw bad("The start date must be on or before the end date.");
        }

        if ((lat == null) != (lng == null)) {
            throw bad("Both latitude and longitude are required for distance filters.");
        }

        if (lat != null && (!Double.isFinite(lat) || !Double.isFinite(lng)
                || lat < -90 || lat > 90 || lng < -180 || lng > 180)) {
            throw bad("The location coordinates are invalid.");
        }

        if (radius != null && (radius < 1 || radius > 100_000)) {
            throw bad("The search radius must be between 1 and 100000 metres.");
        }

        if ((radius != null || "nearest".equals(sort)) && lat == null) {
            throw bad("Allow location access to use distance filters.");
        }

        String keyword = (q != null && q.length() > 100)
                ? q.substring(0, 100)
                : q;

        Sort order = switch (sort == null ? "newest" : sort) {

            case "nearest" -> Sort.unsorted();

            case "oldest" -> Sort.by(
                    Sort.Order.asc("createdAt"),
                    Sort.Order.asc("id")
            );

            case "event" -> Sort.by(
                    Sort.Order.desc("eventDate"),
                    Sort.Order.desc("id")
            );

            default -> Sort.by(
                    Sort.Order.desc("createdAt"),
                    Sort.Order.desc("id")
            );
        };

        var pageable = PageRequest.of(
                Math.max(page, 0),
                Math.min(Math.max(size, 1), 50),
                order
        );

        Specification<Item> specification =
                ItemSpecs.search(keyword, type, category, from, to);

        if (radius != null && lat != null) {
            specification = specification.and(ItemSpecs.within(lat, lng, radius));
        }

        if ("nearest".equals(sort) && lat != null) {
            specification = specification
                    .and(ItemSpecs.hasPin())
                    .and(ItemSpecs.nearest(lat, lng));
        }

        return PageResponse.of(itemRepo.findAll(specification, pageable)
                .map(item -> {

                    ItemResponse response = ItemResponse.from(item, me);

                    return lat == null || item.getLatitude() == null
                            || item.getLongitude() == null
                            ? response
                            : response.withDistance(meters(
                            lat,
                            lng,
                            item.getLatitude(),
                            item.getLongitude()
                    ));
                }));
    }

    // Get map pins
    @Transactional(readOnly = true)
    public List<MapPin> pins(ItemType type) {

        Specification<Item> spec = ItemSpecs
                .search(null, type, null, null, null)
                .and(ItemSpecs.hasPin());

        return itemRepo.findAll(
                        spec,
                        PageRequest.of(
                                0,
                                500,
                                Sort.by(Sort.Direction.DESC, "createdAt")
                        )
                )
                .getContent()
                .stream()
                .map(i -> new MapPin(
                        i.getId(),
                        i.getType(),
                        i.getTitle(),
                        i.getCategory(),
                        i.getLocationText(),
                        i.getEventDate(),
                        i.getLatitude(),
                        i.getLongitude()
                ))
                .toList();
    }

    @Transactional(readOnly = true)
    public List<ItemResponse> mine(String email) {

        User me = user(email);

        return itemRepo.findByPostedByOrderByCreatedAtDesc(me)
                .stream()
                .map(i -> ItemResponse.from(i, me))
                .toList();
    }

    @Transactional
    public ItemResponse update(String email, Long id, ItemRequest r) {

        User me = user(email);
        Item item = find(id);

        assertManager(item, me);
        assertOpen(item);

        if (r.type() != item.getType()) {
            throw bad("The type of a post cannot be changed.");
        }

        apply(item, r);
        syncQuestions(item, r.questions());
        events.publishEvent(new ItemChangedEvent(item.getId()));

        return ItemResponse.detail(item, me);
    }

    @Transactional
    public ItemResponse addImages(String email, Long id, List<MultipartFile> files) {

        User me = user(email);
        Item item = find(id);

        assertManager(item, me);
        assertOpen(item);

        List<MultipartFile> photos = clean(files);

        if (photos.isEmpty()) {
            throw bad("Choose at least one photo.");
        }

        if (item.getImages().size() + photos.size() > MAX_IMAGES) {
            throw bad("A post can have up to 4 photos.");
        }

        List<String> saved = new ArrayList<>();

        try {

            for (MultipartFile f : photos) {
                String name = storage.store(f);
                saved.add(name);
                addImage(item, name);
            }

            itemRepo.saveAndFlush(item);

        } catch (RuntimeException e) {
            saved.forEach(storage::delete);
            throw e;
        }

        return ItemResponse.from(item, me);
    }

    @Transactional
    public void removeImage(String email, Long id, Long imageId) {

        User me = user(email);
        Item item = find(id);

        assertManager(item, me);
        assertOpen(item);

        ItemImage img = item.getImages()
                .stream()
                .filter(i -> i.getId().equals(imageId))
                .findFirst()
                .orElseThrow(() ->
                        new ApiException(HttpStatus.NOT_FOUND, "Photo not found")
                );

        if (item.getType() == ItemType.FOUND && item.getImages().size() == 1) {
            throw bad("A found item needs at least one photo.");
        }

        item.getImages().remove(img);
        storage.delete(img.getFileName());
    }

    @Transactional
    public ItemResponse changeStatus(String email, Long id, ItemStatus target) {

        User me = user(email);
        Item item = find(id);

        assertManager(item, me);

        boolean admin = me.getRole() == Role.ADMIN;

        boolean ownerMove =
                (item.getStatus() == ItemStatus.OPEN && target == ItemStatus.CLOSED)
                        || (item.getStatus() == ItemStatus.CLOSED && target == ItemStatus.OPEN);

        if (!admin && !ownerMove) {
            throw new ApiException(
                    HttpStatus.FORBIDDEN,
                    "You can only close or reopen your own posts."
            );
        }

        // Automatically reject pending claims when the finder closes the post
        if (target == ItemStatus.CLOSED) {
            for (Claim c : claimRepo.findByItemAndStatus(item, ClaimStatus.PENDING)) {
                c.setStatus(ClaimStatus.REJECTED);
                c.setDecisionNote("The finder closed this post.");
                c.getEvents().add(ClaimEvent.of(c, null, ClaimAction.AUTO_REJECTED, "The finder closed this post."));
                notifications.notify(c.getClaimer(), NotificationType.CLAIM_REJECTED, "Claim closed",
                        "The finder closed “" + item.getTitle() + "”.", "/claims/" + c.getId());
            }
        }
        item.setStatus(target);
        events.publishEvent(new ItemChangedEvent(item.getId()));

        return ItemResponse.from(item, me);
    }

    @Transactional
    public void delete(String email, Long id) {

        User me = user(email);
        Item item = find(id);

        assertManager(item, me);

        boolean admin = me.getRole() == Role.ADMIN;

        if (!admin
                && item.getStatus() != ItemStatus.OPEN
                && item.getStatus() != ItemStatus.CLOSED) {

            throw new ApiException(
                    HttpStatus.CONFLICT,
                    "This post has an active claim or was already returned, so it cannot be deleted."
            );
        }

        // Collect private claim proof files
        List<String> proofFiles = item.getClaims().stream()
                .flatMap(c -> c.getProofs().stream())
                .map(ClaimProof::getFileName)
                .toList();

        // Collect item image files
        List<String> files = item.getImages().stream()
                .map(ItemImage::getFileName)
                .toList();
        matchRepo.deleteAllFor(item.getId());

        // Delete item from database
        itemRepo.delete(item);

        // Delete physical files
        files.forEach(storage::delete);
        proofFiles.forEach(storage::deletePrivate);
    }

    // ---------- Helpers ----------

    private void apply(Item item, ItemRequest r) {

        item.setTitle(r.title().trim());
        item.setDescription(r.description().trim());
        item.setCategory(r.category());
        item.setEventDate(r.eventDate());
        item.setEventTime(r.eventTime());
        item.setLocationText(r.locationText().trim());

        item.setFoundHandling(
                item.getType() == ItemType.FOUND
                        ? (r.foundHandling() != null
                        ? r.foundHandling()
                        : FoundHandling.WITH_FINDER)
                        : null
        );

        // Validate map coordinates
        if ((r.latitude() == null) != (r.longitude() == null)) {
            throw bad("Pick a point on the map, or leave the pin empty.");
        }

        item.setLatitude(r.latitude());
        item.setLongitude(r.longitude());
    }

    private void syncQuestions(Item item, List<QuestionDto> questions) {
        if (item.getType() != ItemType.FOUND) {
            return;
        }

        List<QuestionDto> questionsToSave = questions == null ? List.of() : questions;
        if (questionsToSave.isEmpty() || questionsToSave.size() > 3) {
            throw bad("Add 1 to 3 verification questions.");
        }

        item.getQuestions().clear();
        for (int i = 0; i < questionsToSave.size(); i++) {
            QuestionDto question = questionsToSave.get(i);
            VerificationQuestion verificationQuestion = new VerificationQuestion();
            verificationQuestion.setItem(item);
            verificationQuestion.setQuestion(question.question().trim());
            verificationQuestion.setExpectedAnswer(question.answer().trim());
            verificationQuestion.setSortOrder(i);
            item.getQuestions().add(verificationQuestion);
        }
    }

    private void addImage(Item item, String fileName) {

        ItemImage img = new ItemImage();

        img.setItem(item);
        img.setFileName(fileName);
        img.setSortOrder(item.getImages().size());

        item.getImages().add(img);
    }

    private List<MultipartFile> clean(List<MultipartFile> files) {

        return files == null
                ? List.of()
                : files.stream()
                .filter(f -> !f.isEmpty())
                .toList();
    }

    private User user(String email) {

        return userRepo.findByEmail(email)
                .orElseThrow(() ->
                        new ApiException(HttpStatus.UNAUTHORIZED, "User not found")
                );
    }

    private Item find(Long id) {

        return itemRepo.findById(id)
                .orElseThrow(() ->
                        new ApiException(HttpStatus.NOT_FOUND, "Item not found")
                );
    }

    private void assertManager(Item item, User me) {

        boolean owner = item.getPostedBy().getId().equals(me.getId());

        if (!owner && me.getRole() != Role.ADMIN) {
            throw new ApiException(
                    HttpStatus.FORBIDDEN,
                    "You can only change your own posts."
            );
        }
    }

    private void assertOpen(Item item) {

        if (item.getStatus() != ItemStatus.OPEN) {
            throw new ApiException(
                    HttpStatus.CONFLICT,
                    "Only open posts can be edited."
            );
        }
    }

    // Calculate distance between two GPS coordinates in meters
    private static int meters(
            double lat1,
            double lng1,
            double lat2,
            double lng2) {

        double r = 6_371_000;

        double p1 = Math.toRadians(lat1);
        double p2 = Math.toRadians(lat2);

        double dp = p2 - p1;
        double dl = Math.toRadians(lng2 - lng1);

        double a = Math.sin(dp / 2) * Math.sin(dp / 2)
                + Math.cos(p1) * Math.cos(p2)
                * Math.sin(dl / 2) * Math.sin(dl / 2);

        return (int) Math.round(
                2 * r * Math.asin(Math.sqrt(a))
        );
    }

    private ApiException bad(String msg) {
        return new ApiException(HttpStatus.BAD_REQUEST, msg);
    }
    private final ApplicationEventPublisher events;
    private final ItemMatchRepository matchRepo;
    private final NotificationService notifications;
}
