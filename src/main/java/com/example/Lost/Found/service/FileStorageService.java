package com.example.Lost.Found.service;

import com.example.Lost.Found.entity.StoredFile;
import com.example.Lost.Found.exception.ApiException;
import com.example.Lost.Found.repo.StoredFileRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.multipart.MultipartFile;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.NoSuchFileException;
import java.nio.file.Path;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

@Service
@RequiredArgsConstructor
public class FileStorageService {
    private static final Set<String> TYPES = Set.of("image/jpeg", "image/png", "image/webp");
    private static final Map<String, String> EXT = Map.of("image/jpeg", ".jpg", "image/png", ".png", "image/webp", ".webp");
    private static final Map<String, String> CONTENT_TYPES = Map.of(
            ".jpg", "image/jpeg", ".jpeg", "image/jpeg",
            ".png", "image/png", ".webp", "image/webp");

    private final StoredFileRepository repo;

    @Value("${app.upload-dir:uploads}")
    private String uploadDirectory;

    @Value("${app.private-upload-dir:private-uploads}")
    private String privateUploadDirectory;

    @Transactional public String store(MultipartFile file) { return save(file, false); }
    @Transactional public String storePrivate(MultipartFile file) { return save(file, true); }
    @Transactional public void delete(String name) { repo.deleteByName(name); }
    @Transactional public void deletePrivate(String name) { repo.deleteByName(name); }

    @Transactional(readOnly = true)
    public StoredFile loadPublic(String name) {
        return repo.findByNameAndPrivateFile(name, false)
                .orElseGet(() -> loadLegacy(name, false));
    }

    @Transactional(readOnly = true)
    public StoredFile loadPrivate(String name) {
        return repo.findByNameAndPrivateFile(name, true)
                .orElseGet(() -> loadLegacy(name, true));
    }

    private StoredFile loadLegacy(String name, boolean isPrivate) {
        int dot = name.lastIndexOf('.');
        String contentType = dot < 0 ? null
                : CONTENT_TYPES.get(name.substring(dot).toLowerCase(Locale.ROOT));
        if (contentType == null) {
            throw new ApiException(HttpStatus.NOT_FOUND, "File not found");
        }

        Path root = Path.of(isPrivate ? privateUploadDirectory : uploadDirectory).toAbsolutePath().normalize();
        Path path = root.resolve(name).normalize();
        if (!path.startsWith(root) || !root.equals(path.getParent())) {
            throw new ApiException(HttpStatus.NOT_FOUND, "File not found");
        }

        try {
            Path realRoot = root.toRealPath();
            Path realPath = path.toRealPath();
            if (!realPath.startsWith(realRoot) || !Files.isRegularFile(realPath)) {
                throw new ApiException(HttpStatus.NOT_FOUND, "File not found");
            }

            StoredFile file = new StoredFile();
            file.setName(name);
            file.setContentType(contentType);
            file.setPrivateFile(isPrivate);
            file.setData(Files.readAllBytes(realPath));
            return file;
        } catch (NoSuchFileException e) {
            throw new ApiException(HttpStatus.NOT_FOUND, "File not found");
        } catch (IOException e) {
            throw new ApiException(HttpStatus.INTERNAL_SERVER_ERROR, "Could not read the photo.");
        }
    }

    private String save(MultipartFile file, boolean isPrivate) {
        String type = file.getContentType();
        if (type == null || !TYPES.contains(type)) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "Only JPG, PNG or WebP photos are allowed.");
        }
        try {
            byte[] data = file.getBytes();
            if (!looksLikeImage(data, type)) {
                throw new ApiException(HttpStatus.BAD_REQUEST, "That file is not a valid image.");
            }
            StoredFile f = new StoredFile();
            f.setName(UUID.randomUUID() + EXT.get(type));
            f.setContentType(type);
            f.setPrivateFile(isPrivate);
            f.setData(data);
            repo.save(f);
            return f.getName();
        } catch (IOException e) {
            throw new ApiException(HttpStatus.INTERNAL_SERVER_ERROR, "Could not save the photo. Please try again.");
        }
    }

    // checks the real file signature, not just the type the browser claimed
    private boolean looksLikeImage(byte[] h, String type) {
        if (h.length < 12) return false;
        return switch (type) {
            case "image/jpeg" -> (h[0] & 0xFF) == 0xFF && (h[1] & 0xFF) == 0xD8 && (h[2] & 0xFF) == 0xFF;
            case "image/png" -> (h[0] & 0xFF) == 0x89 && h[1] == 'P' && h[2] == 'N' && h[3] == 'G';
            case "image/webp" -> h[0] == 'R' && h[1] == 'I' && h[2] == 'F' && h[3] == 'F'
                    && h[8] == 'W' && h[9] == 'E' && h[10] == 'B' && h[11] == 'P';
            default -> false;
        };
    }
}