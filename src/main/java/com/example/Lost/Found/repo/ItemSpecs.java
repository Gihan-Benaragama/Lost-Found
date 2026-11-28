package com.example.Lost.Found.repo;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import com.example.Lost.Found.entity.Item;
import com.example.Lost.Found.enums.ItemCategory;
import com.example.Lost.Found.enums.ItemStatus;
import com.example.Lost.Found.enums.ItemType;
import jakarta.persistence.criteria.CriteriaBuilder;
import jakarta.persistence.criteria.Expression;
import jakarta.persistence.criteria.Predicate;
import jakarta.persistence.criteria.Root;
import org.springframework.data.jpa.domain.Specification;

public final class ItemSpecs {
    private ItemSpecs() {}

    public static Specification<Item> search(
            String q,
            ItemType type,
            ItemCategory category,
            LocalDate from,
            LocalDate to) {
        return (root, query, cb) -> {
            List<Predicate> predicates = new ArrayList<>();
            predicates.add(root.get("status").in(ItemStatus.OPEN, ItemStatus.MATCHED));

            if (type != null) {
                predicates.add(cb.equal(root.get("type"), type));
            }
            if (category != null) {
                predicates.add(cb.equal(root.get("category"), category));
            }
            if (from != null) {
                predicates.add(cb.greaterThanOrEqualTo(root.<LocalDate>get("eventDate"), from));
            }
            if (to != null) {
                predicates.add(cb.lessThanOrEqualTo(root.<LocalDate>get("eventDate"), to));
            }

            if (q != null && !q.isBlank()) {
                String[] words = q.trim().toLowerCase(Locale.ROOT).split("\\s+");
                for (int i = 0; i < Math.min(words.length, 5); i++) {
                    String pattern = "%" + escape(words[i]) + "%";
                    predicates.add(cb.or(
                            cb.like(cb.lower(root.<String>get("title")), pattern, '\\'),
                            cb.like(cb.lower(root.<String>get("description")), pattern, '\\'),
                            cb.like(cb.lower(root.<String>get("locationText")), pattern, '\\'),
                            cb.like(cb.lower(root.get("category").as(String.class)), pattern, '\\')));
                }
            }

            return cb.and(predicates.toArray(new Predicate[0]));
        };
    }

    public static Specification<Item> hasPin() {
        return (root, query, cb) -> cb.and(
                cb.isNotNull(root.get("latitude")),
                cb.isNotNull(root.get("longitude")));
    }

    public static Specification<Item> within(double lat, double lng, double radiusMeters) {
        return (root, query, cb) -> cb.and(
                cb.isNotNull(root.get("latitude")),
                cb.isNotNull(root.get("longitude")),
                cb.lessThanOrEqualTo(
                        distanceSquared(root, cb, lat, lng),
                        radiusMeters * radiusMeters));
    }

    public static Specification<Item> nearest(double lat, double lng) {
        return (root, query, cb) -> {
            if (query != null && !Long.class.equals(query.getResultType())) {
                query.orderBy(
                        cb.asc(distanceSquared(root, cb, lat, lng)),
                        cb.asc(root.get("id")));
            }
            return cb.conjunction();
        };
    }

    private static Expression<Double> distanceSquared(
            Root<Item> root,
            CriteriaBuilder cb,
            double lat,
            double lng) {
        double metersPerDegreeLat = 111_320.0;
        double metersPerDegreeLng = metersPerDegreeLat * Math.cos(Math.toRadians(lat));

        Expression<Double> dy = cb.prod(
                cb.diff(root.<Double>get("latitude"), lat),
                metersPerDegreeLat);
        Expression<Double> dx = cb.prod(
                cb.diff(root.<Double>get("longitude"), lng),
                metersPerDegreeLng);

        return cb.sum(cb.prod(dx, dx), cb.prod(dy, dy));
    }

    private static String escape(String value) {
        return value.replace("\\", "\\\\")
                .replace("%", "\\%")
                .replace("_", "\\_");
    }
}
