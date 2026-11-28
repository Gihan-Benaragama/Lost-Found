package com.example.Lost.Found.dto;

import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalTime;
import java.util.List;
import com.example.Lost.Found.entity.Item;
import com.example.Lost.Found.entity.Role;
import com.example.Lost.Found.entity.User;
import com.example.Lost.Found.enums.FoundHandling;
import com.example.Lost.Found.enums.ItemCategory;
import com.example.Lost.Found.enums.ItemStatus;
import com.example.Lost.Found.enums.ItemType;

public record ItemResponse(
        Long id, ItemType type, String title, String description, ItemCategory category,
        ItemStatus status, LocalDate eventDate, LocalTime eventTime, String locationText,
        FoundHandling foundHandling, List<ImageDto> images, String postedByName,
        boolean mine, boolean canManage, Instant createdAt,
        Double latitude, Double longitude, Integer distanceMeters,
        boolean claimable, List<QuestionDto> questions) {

    public record ImageDto(Long id, String url) {}

    public static ItemResponse from(Item i, User viewer) { return build(i, viewer, false); }

    // detail view: includes the verification questions and answers, for the owner and admins only
    public static ItemResponse detail(Item i, User viewer) { return build(i, viewer, true); }

    private static ItemResponse build(Item i, User viewer, boolean withQuestions) {
        boolean mine = i.getPostedBy().getId().equals(viewer.getId());
        boolean manage = mine || viewer.getRole() == Role.ADMIN;
        boolean claimable = i.getType() == ItemType.FOUND && i.getStatus() == ItemStatus.OPEN
                && !mine && !i.getQuestions().isEmpty();
        List<QuestionDto> qs = (withQuestions && manage)
                ? i.getQuestions().stream().map(q -> new QuestionDto(q.getQuestion(), q.getExpectedAnswer())).toList()
                : List.of();
        return new ItemResponse(
                i.getId(), i.getType(), i.getTitle(), i.getDescription(), i.getCategory(),
                i.getStatus(), i.getEventDate(), i.getEventTime(), i.getLocationText(),
                i.getFoundHandling(),
                i.getImages().stream().map(img -> new ImageDto(img.getId(), "/uploads/" + img.getFileName())).toList(),
                i.getPostedBy().getFullName(), mine, manage, i.getCreatedAt(),
                i.getLatitude(), i.getLongitude(), null, claimable, qs);
    }

    public ItemResponse withDistance(Integer meters) {
        return new ItemResponse(id, type, title, description, category, status, eventDate, eventTime,
                locationText, foundHandling, images, postedByName, mine, canManage, createdAt,
                latitude, longitude, meters, claimable, questions);
    }
}