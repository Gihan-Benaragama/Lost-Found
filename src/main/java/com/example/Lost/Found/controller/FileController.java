package com.example.Lost.Found.controller;

import com.example.Lost.Found.entity.StoredFile;
import com.example.Lost.Found.service.FileStorageService;
import lombok.RequiredArgsConstructor;
import org.springframework.http.CacheControl;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RestController;

import java.time.Duration;

@RestController
@RequiredArgsConstructor
public class FileController {
    private final FileStorageService storage;

    @GetMapping("/uploads/{name:.+}")
    public ResponseEntity<byte[]> get(@PathVariable String name) {
        StoredFile f = storage.loadPublic(name);
        return ResponseEntity.ok()
                .contentType(MediaType.parseMediaType(f.getContentType()))
                .cacheControl(CacheControl.maxAge(Duration.ofDays(30)).cachePublic().immutable())
                .header("X-Content-Type-Options", "nosniff")
                .body(f.getData());
    }
}