package com.mintues.conv.minutes_converter.service;

import com.mintues.conv.minutes_converter.config.FileConversionConfig;
import com.mintues.conv.minutes_converter.exception.FileConversionException;
import java.io.IOException;
import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;
import org.springframework.web.multipart.MultipartFile;

/**
 * Manages isolated temporary per-session file storage, ownership checks, safe paths,
 * and scheduled automatic cleanup after retention expiry.
 */
@Service
public class FileStorageService {

    public record StoredFile(
            String fileId,
            String sessionId,
            String originalFilename,
            String format,
            String mimeType,
            Path path,
            long sizeBytes,
            Instant createdAt) {
    }

    private final FileConversionConfig config;
    private final Map<String, StoredFile> registry = new ConcurrentHashMap<>();

    public FileStorageService(FileConversionConfig config) {
        this.config = config;
        try {
            Files.createDirectories(config.getTempDirectory());
        } catch (IOException ex) {
            throw new IllegalStateException("Unable to create File Studio temp directory.", ex);
        }
    }

    public StoredFile saveUploadedFile(
            MultipartFile multipartFile,
            String sessionId,
            String safeFilename,
            String format,
            String mimeType) {
        String fileId = UUID.randomUUID().toString();
        Path targetPath = resolveSafeSessionFile(sessionId, fileId + "_" + safeFilename);

        try (InputStream in = multipartFile.getInputStream()) {
            Files.copy(in, targetPath, StandardCopyOption.REPLACE_EXISTING);
            long size = Files.size(targetPath);
            StoredFile stored = new StoredFile(
                    fileId, sessionId, safeFilename, format, mimeType, targetPath, size, Instant.now());
            registry.put(fileId, stored);
            return stored;
        } catch (IOException ex) {
            deleteQuietly(targetPath);
            throw new FileConversionException("Failed to store uploaded file safely.", ex);
        }
    }

    public StoredFile registerGeneratedFile(
            String sessionId,
            String outputFilename,
            String format,
            String mimeType,
            Path generatedPath) {
        String fileId = UUID.randomUUID().toString();
        try {
            long size = Files.size(generatedPath);
            StoredFile stored = new StoredFile(
                    fileId, sessionId, outputFilename, format, mimeType, generatedPath, size, Instant.now());
            registry.put(fileId, stored);
            return stored;
        } catch (IOException ex) {
            throw new FileConversionException("Generated output file could not be read.", ex);
        }
    }

    public Path allocateOutputPath(String sessionId, String outputFilename) {
        String safeName = outputFilename.replaceAll("[^a-zA-Z0-9._-]", "_");
        return resolveSafeSessionFile(sessionId, UUID.randomUUID() + "_" + safeName);
    }

    public StoredFile getOwnedFile(String fileId, String sessionId) {
        if (fileId == null || fileId.isBlank()) {
            throw new FileConversionException("File ID is required.");
        }
        StoredFile stored = registry.get(fileId);
        if (stored == null || !Files.exists(stored.path())) {
            throw new FileConversionException("File not found or has expired.");
        }
        if (!stored.sessionId().equals(sessionId)) {
            throw new FileConversionException("Access denied: you do not own this file.");
        }
        return stored;
    }

    public void updateStoredMetadata(String fileId, String format, String mimeType) {
        registry.computeIfPresent(fileId, (id, old) -> new StoredFile(
                old.fileId(), old.sessionId(), old.originalFilename(),
                format, mimeType, old.path(), old.sizeBytes(), old.createdAt()));
    }

    public void deleteFile(String fileId) {
        StoredFile removed = registry.remove(fileId);
        if (removed != null) {
            deleteQuietly(removed.path());
        }
    }

    public void clearSession(String sessionId) {
        registry.entrySet().removeIf(entry -> {
            if (entry.getValue().sessionId().equals(sessionId)) {
                deleteQuietly(entry.getValue().path());
                return true;
            }
            return false;
        });
    }

    @Scheduled(fixedDelay = 300_000)
    public void cleanupExpiredFiles() {
        Instant cutoff = Instant.now().minus(config.getRetentionMinutes(), ChronoUnit.MINUTES);
        cleanupFilesOlderThan(cutoff);
    }

    public int cleanupFilesOlderThan(Instant cutoff) {
        int[] removedCount = {0};
        registry.entrySet().removeIf(entry -> {
            if (entry.getValue().createdAt().isBefore(cutoff)) {
                deleteQuietly(entry.getValue().path());
                removedCount[0]++;
                return true;
            }
            return false;
        });
        return removedCount[0];
    }

    private Path resolveSafeSessionFile(String sessionId, String filename) {
        String safeSession = (sessionId == null || sessionId.isBlank())
                ? "default"
                : sessionId.replaceAll("[^a-zA-Z0-9_-]", "_");
        Path sessionDir = config.getTempDirectory().resolve(safeSession).normalize();
        if (!sessionDir.startsWith(config.getTempDirectory())) {
            throw new FileConversionException("Invalid session storage path.");
        }
        try {
            Files.createDirectories(sessionDir);
        } catch (IOException ex) {
            throw new FileConversionException("Could not initialize temporary session storage.", ex);
        }

        Path resolved = sessionDir.resolve(filename).normalize();
        if (!resolved.startsWith(sessionDir)) {
            throw new FileConversionException("Path traversal detected.");
        }
        return resolved;
    }

    private void deleteQuietly(Path path) {
        try {
            Files.deleteIfExists(path);
        } catch (IOException ignored) {
        }
    }
}
