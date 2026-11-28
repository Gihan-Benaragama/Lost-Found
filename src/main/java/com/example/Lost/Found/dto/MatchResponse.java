package com.example.Lost.Found.dto;

import com.example.Lost.Found.entity.Item;
import com.example.Lost.Found.entity.ItemMatch;
import com.example.Lost.Found.enums.ItemCategory;
import com.example.Lost.Found.enums.ItemType;
import io.jsonwebtoken.lang.Arrays;

import java.time.LocalDate;
import java.util.List;

public record MatchResponse(String label, List<String> reasons, Other item) {
    public record Other(Long id, ItemType type, String title, ItemCategory category,
                        String locationText, LocalDate eventDate, String imageUrl) {}

    public static MatchResponse of(ItemMatch m, Item o) {
        String label = m.getScore() >= 75 ? "Strong match" : m.getScore() >= 60 ? "Good match" : "Possible match";
        List<String> reasons = (m.getReasons() == null || m.getReasons().isBlank())
                ? List.of() : Arrays.asList(m.getReasons().split("\\s*\\|\\s*"));
        String img = o.getImages().isEmpty() ? null : "/uploads/" + o.getImages().get(0).getFileName();
        return new MatchResponse(label, reasons,
                new Other(o.getId(), o.getType(), o.getTitle(), o.getCategory(),
                        o.getLocationText(), o.getEventDate(), img));
    }
}
