package com.taskorbit.modules.storage;

import com.taskorbit.common.ApiException;
import com.taskorbit.common.ApiResponse;
import com.taskorbit.domain.entity.StoredFile;
import com.taskorbit.domain.repository.StoredFileRepository;
import com.taskorbit.security.AuthPrincipal;
import com.taskorbit.security.TenantContext;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.core.io.Resource;
import org.springframework.core.io.UrlResource;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.stereotype.Service;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.multipart.MultipartFile;

import java.io.IOException;
import java.io.InputStream;
import java.net.MalformedURLException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.nio.file.StandardCopyOption;
import java.time.Instant;
import java.util.Set;
import java.util.UUID;

@Service
public class FileStorageService {

    private static final Set<String> ALLOWED_CONTENT_TYPES = Set.of(
            "image/jpeg", "image/png", "image/webp", "image/gif",
            "application/pdf"
    );

    private final Path rootDir;
    private final long maxFileSizeBytes;
    private final StoredFileRepository storedFileRepository;

    public FileStorageService(
            @Value("${taskorbit.storage.local-dir:./uploads}") String localDir,
            @Value("${taskorbit.storage.max-file-size-bytes:10485760}") long maxFileSizeBytes,
            StoredFileRepository storedFileRepository
    ) {
        this.rootDir = Paths.get(localDir).toAbsolutePath().normalize();
        this.maxFileSizeBytes = maxFileSizeBytes;
        this.storedFileRepository = storedFileRepository;
        try {
            Files.createDirectories(this.rootDir);
        } catch (IOException e) {
            throw new IllegalStateException("Could not initialize upload directory", e);
        }
    }

    public StoredFileDto store(MultipartFile file, String category) {
        if (file == null || file.isEmpty()) {
            throw ApiException.badRequest("Please select a non-empty file to upload.");
        }
        if (file.getSize() > maxFileSizeBytes) {
            throw ApiException.badRequest("File exceeds maximum allowed size of 10 MB.");
        }
        String contentType = file.getContentType();
        if (contentType == null || !ALLOWED_CONTENT_TYPES.contains(contentType.toLowerCase())) {
            throw ApiException.badRequest("Unsupported file type. Allowed: JPEG, PNG, WebP, GIF, PDF.");
        }
        String ext = switch (contentType.toLowerCase()) {
            case "image/jpeg" -> ".jpg";
            case "image/png" -> ".png";
            case "image/webp" -> ".webp";
            case "image/gif" -> ".gif";
            case "application/pdf" -> ".pdf";
            default -> ".bin";
        };
        String safeOrig = sanitizeFilename(file.getOriginalFilename());
        String storedName = UUID.randomUUID() + ext;
        Path target = rootDir.resolve(storedName).normalize();
        if (!target.startsWith(rootDir)) {
            throw ApiException.badRequest("Invalid file path.");
        }
        try (InputStream in = file.getInputStream()) {
            Files.copy(in, target, StandardCopyOption.REPLACE_EXISTING);
        } catch (IOException e) {
            throw ApiException.badRequest("Failed to store uploaded file.");
        }

        AuthPrincipal user = TenantContext.currentUser();
        StoredFile meta = new StoredFile();
        meta.setCompanyId(user.companyId());
        meta.setUploadedByUserId(user.userId());
        meta.setOriginalFilename(safeOrig);
        meta.setStoredFilename(storedName);
        meta.setContentType(contentType);
        meta.setSizeBytes(file.getSize());
        meta.setCategory(category == null || category.isBlank() ? "GENERAL" : category.toUpperCase());
        meta = storedFileRepository.save(meta);
        return StoredFileDto.from(meta);
    }

    public LoadedFile loadForCurrentTenant(UUID fileId) {
        StoredFile meta = storedFileRepository.findById(fileId)
                .orElseThrow(() -> ApiException.notFound("File not found."));
        if (meta.getCompanyId() != null) {
            TenantContext.assertTenantAccess(meta.getCompanyId());
        }
        Path path = rootDir.resolve(meta.getStoredFilename()).normalize();
        if (!path.startsWith(rootDir) || !Files.exists(path)) {
            throw ApiException.notFound("File content not found on storage.");
        }
        try {
            Resource resource = new UrlResource(path.toUri());
            return new LoadedFile(meta, resource);
        } catch (MalformedURLException e) {
            throw ApiException.notFound("File could not be read.");
        }
    }

    private String sanitizeFilename(String raw) {
        if (raw == null || raw.isBlank()) return "file";
        String name = Paths.get(raw).getFileName().toString();
        name = name.replaceAll("[^a-zA-Z0-9._-]", "_");
        return name.length() > 180 ? name.substring(0, 180) : name;
    }

    public record LoadedFile(StoredFile meta, Resource resource) {}

    public record StoredFileDto(
            UUID id, String originalFilename, String contentType, long sizeBytes,
            String category, String downloadUrl, Instant createdAt
    ) {
        static StoredFileDto from(StoredFile f) {
            return new StoredFileDto(f.getId(), f.getOriginalFilename(), f.getContentType(),
                    f.getSizeBytes(), f.getCategory(), "/api/files/" + f.getId(), f.getCreatedAt());
        }
    }

    @RestController
    @RequestMapping("/api/files")
    @Tag(name = "File Storage")
    public static class FileController {
        private final FileStorageService storageService;

        public FileController(FileStorageService storageService) {
            this.storageService = storageService;
        }

        @PostMapping(consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
        public ApiResponse<StoredFileDto> upload(
                @RequestParam("file") MultipartFile file,
                @RequestParam(defaultValue = "GENERAL") String category
        ) {
            return ApiResponse.ok("File uploaded successfully.", storageService.store(file, category));
        }

        @GetMapping("/{fileId}")
        public ResponseEntity<Resource> download(@PathVariable UUID fileId) {
            LoadedFile loaded = storageService.loadForCurrentTenant(fileId);
            return ResponseEntity.ok()
                    .contentType(MediaType.parseMediaType(loaded.meta().getContentType()))
                    .header(HttpHeaders.CONTENT_DISPOSITION, "inline; filename=\"" + loaded.meta().getOriginalFilename() + "\"")
                    .body(loaded.resource());
        }
    }
}
