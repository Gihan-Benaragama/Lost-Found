package com.example.Lost.Found.controller;

import java.time.LocalDate;
import java.util.List;
import com.example.Lost.Found.dto.ItemRequest;
import com.example.Lost.Found.dto.ItemResponse;
import com.example.Lost.Found.dto.MapPin;
import com.example.Lost.Found.dto.PageResponse;
import com.example.Lost.Found.enums.ItemCategory;
import com.example.Lost.Found.enums.ItemStatus;
import com.example.Lost.Found.enums.ItemType;
import com.example.Lost.Found.service.ItemService;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.security.core.userdetails.UserDetails;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RequestPart;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;

@RestController
@RequestMapping("/api/items")
@RequiredArgsConstructor
public class ItemController {
    private final ItemService items;

    @PostMapping(consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    public ResponseEntity<ItemResponse> create(
            @AuthenticationPrincipal UserDetails me,
            @Valid @RequestPart("data") ItemRequest data,
            @RequestPart(value = "images", required = false) List<MultipartFile> images) {
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(items.create(me.getUsername(), data, images));
    }

    @GetMapping
    public PageResponse<ItemResponse> search(
            @AuthenticationPrincipal UserDetails me,
            @RequestParam(required = false) String q,
            @RequestParam(required = false) ItemType type,
            @RequestParam(required = false) ItemCategory category,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate from,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate to,
            @RequestParam(required = false) Double lat,
            @RequestParam(required = false) Double lng,
            @RequestParam(required = false) Integer radius,
            @RequestParam(defaultValue = "newest") String sort,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "12") int size) {
        return items.search(me.getUsername(), q, type, category, from, to, lat, lng, radius, sort, page, size);
    }

    @GetMapping("/map")
    public List<MapPin> map(@RequestParam(required = false) ItemType type) {
        return items.pins(type);
    }

    @GetMapping("/mine")
    public List<ItemResponse> mine(@AuthenticationPrincipal UserDetails me) {
        return items.mine(me.getUsername());
    }

    @GetMapping("/{id}")
    public ItemResponse get(@AuthenticationPrincipal UserDetails me, @PathVariable Long id) {
        return items.get(me.getUsername(), id);
    }

    @PutMapping("/{id}")
    public ItemResponse update(@AuthenticationPrincipal UserDetails me, @PathVariable Long id,
                               @Valid @RequestBody ItemRequest data) {
        return items.update(me.getUsername(), id, data);
    }

    @PatchMapping("/{id}/status")
    public ItemResponse status(@AuthenticationPrincipal UserDetails me, @PathVariable Long id,
                               @RequestParam ItemStatus status) {
        return items.changeStatus(me.getUsername(), id, status);
    }

    @PostMapping(value = "/{id}/images", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    public ItemResponse addImages(@AuthenticationPrincipal UserDetails me, @PathVariable Long id,
                                  @RequestPart("images") List<MultipartFile> images) {
        return items.addImages(me.getUsername(), id, images);
    }

    @DeleteMapping("/{id}/images/{imageId}")
    public ResponseEntity<Void> removeImage(@AuthenticationPrincipal UserDetails me,
                                            @PathVariable Long id, @PathVariable Long imageId) {
        items.removeImage(me.getUsername(), id, imageId);
        return ResponseEntity.noContent().build();
    }

    @DeleteMapping("/{id}")
    public ResponseEntity<Void> delete(@AuthenticationPrincipal UserDetails me, @PathVariable Long id) {
        items.delete(me.getUsername(), id);
        return ResponseEntity.noContent().build();
    }
}