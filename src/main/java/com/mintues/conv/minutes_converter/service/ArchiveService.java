package com.mintues.conv.minutes_converter.service;

import com.mintues.conv.minutes_converter.exception.FileConversionException;
import com.mintues.conv.minutes_converter.model.ConversionStatus;
import com.mintues.conv.minutes_converter.model.FileConversionResponse;
import com.mintues.conv.minutes_converter.service.FileStorageService.StoredFile;
import java.io.BufferedInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.zip.GZIPInputStream;
import java.util.zip.GZIPOutputStream;
import java.util.zip.ZipEntry;
import java.util.zip.ZipOutputStream;
import org.apache.commons.compress.archivers.ArchiveEntry;
import org.apache.commons.compress.archivers.ArchiveInputStream;
import org.apache.commons.compress.archivers.sevenz.SevenZArchiveEntry;
import org.apache.commons.compress.archivers.sevenz.SevenZFile;
import org.apache.commons.compress.archivers.tar.TarArchiveEntry;
import org.apache.commons.compress.archivers.tar.TarArchiveInputStream;
import org.apache.commons.compress.archivers.tar.TarArchiveOutputStream;
import org.apache.commons.compress.archivers.zip.ZipArchiveInputStream;
import org.apache.commons.compress.compressors.gzip.GzipCompressorInputStream;
import org.apache.commons.compress.compressors.gzip.GzipCompressorOutputStream;
import org.springframework.stereotype.Service;

/**
 * Handles Archive creation, extraction, GZIP compression/decompression, ZIP <-> TAR conversion,
 * and batch result bundling, with ZIP-Slip and ZIP-Bomb protection.
 */
@Service
public class ArchiveService {

    private static final int MAX_ARCHIVE_ENTRIES = 1000;
    private static final long MAX_UNCOMPRESSED_BYTES = 200L * 1024L * 1024L; // 200 MB
    private static final Set<String> BLOCKED_EXTENSIONS = Set.of(
            "exe", "bat", "cmd", "sh", "msi", "dll", "jar", "com", "scr", "ps1", "vbs"
    );

    private final FileStorageService storageService;
    private final FileDetectionService detectionService;

    public ArchiveService(FileStorageService storageService, FileDetectionService detectionService) {
        this.storageService = storageService;
        this.detectionService = detectionService;
    }

    public FileConversionResponse createArchive(List<String> fileIds, String archiveFormat, String sessionId) {
        if (fileIds == null || fileIds.isEmpty()) {
            throw new FileConversionException("Select at least one file to archive.");
        }
        String fmt = detectionService.normalizeFormat(archiveFormat);
        List<StoredFile> files = fileIds.stream()
                .map(id -> storageService.getOwnedFile(id, sessionId))
                .toList();

        long origTotal = files.stream().mapToLong(StoredFile::sizeBytes).sum();

        try {
            return switch (fmt) {
                case "zip" -> createZip(files, origTotal, sessionId);
                case "tar" -> createTar(files, origTotal, sessionId, false);
                case "tar.gz", "tgz" -> createTar(files, origTotal, sessionId, true);
                case "gz" -> compressSingleGzip(files.get(0), sessionId);
                default -> throw new FileConversionException("Unsupported archive output format: ." + fmt);
            };
        } catch (IOException ex) {
            throw new FileConversionException("Archive creation failed: " + ex.getMessage(), ex);
        }
    }

    public FileConversionResponse convertOrExtractArchive(String fileId, String targetFormat, String sessionId) {
        StoredFile source = storageService.getOwnedFile(fileId, sessionId);
        String src = source.format();
        String target = detectionService.normalizeFormat(targetFormat);

        try {
            if ("gz".equals(src) && !"tar.gz".equals(src)) {
                return decompressGzip(source, sessionId);
            }
            if ("zip".equals(src) && ("tar".equals(target) || "tar.gz".equals(target))) {
                return repackArchive(source, target, sessionId);
            }
            if (("tar".equals(src) || "tar.gz".equals(src) || "tgz".equals(src) || "7z".equals(src))
                    && ("zip".equals(target) || "extract".equals(target) || "tar".equals(target))) {
                return repackArchive(source, "extract".equals(target) ? "zip" : target, sessionId);
            }
            if ("zip".equals(src) && "extract".equals(target)) {
                return inspectAndSanitizeZip(source, sessionId);
            }
            throw new FileConversionException("Unsupported archive operation: " + src + " -> " + target);
        } catch (IOException ex) {
            throw new FileConversionException("Archive operation failed: " + ex.getMessage(), ex);
        }
    }

    private FileConversionResponse createZip(
            List<StoredFile> files, long origTotal, String sessionId) throws IOException {
        String outName = "omnicalc_bundle.zip";
        Path outPath = storageService.allocateOutputPath(sessionId, outName);
        try (ZipOutputStream zos = new ZipOutputStream(Files.newOutputStream(outPath))) {
            for (StoredFile sf : files) {
                zos.putNextEntry(new ZipEntry(sf.originalFilename()));
                Files.copy(sf.path(), zos);
                zos.closeEntry();
            }
        }
        return buildResult(files.get(0).fileId(), outName, "zip", outPath, origTotal, sessionId,
                "Bundled " + files.size() + " file(s) into ZIP archive.");
    }

    private FileConversionResponse createTar(
            List<StoredFile> files, long origTotal, String sessionId, boolean gzip) throws IOException {
        String ext = gzip ? "tar.gz" : "tar";
        String outName = "omnicalc_bundle." + ext;
        Path outPath = storageService.allocateOutputPath(sessionId, outName);

        try (OutputStream fileOut = Files.newOutputStream(outPath);
             OutputStream maybeGz = gzip ? new GzipCompressorOutputStream(fileOut) : fileOut;
             TarArchiveOutputStream tarOut = new TarArchiveOutputStream(maybeGz)) {
            tarOut.setLongFileMode(TarArchiveOutputStream.LONGFILE_POSIX);
            for (StoredFile sf : files) {
                TarArchiveEntry entry = new TarArchiveEntry(sf.originalFilename());
                entry.setSize(sf.sizeBytes());
                tarOut.putArchiveEntry(entry);
                Files.copy(sf.path(), tarOut);
                tarOut.closeArchiveEntry();
            }
            tarOut.finish();
        }
        return buildResult(files.get(0).fileId(), outName, gzip ? "gz" : "tar", outPath, origTotal, sessionId,
                "Created " + ext.toUpperCase(Locale.ROOT) + " archive with " + files.size() + " file(s).");
    }

    private FileConversionResponse compressSingleGzip(StoredFile source, String sessionId) throws IOException {
        String outName = source.originalFilename() + ".gz";
        Path outPath = storageService.allocateOutputPath(sessionId, outName);
        try (InputStream in = Files.newInputStream(source.path());
             GZIPOutputStream gzos = new GZIPOutputStream(Files.newOutputStream(outPath))) {
            in.transferTo(gzos);
        }
        return buildResult(source.fileId(), outName, "gz", outPath, source.sizeBytes(), sessionId,
                "GZIP compressed " + source.originalFilename() + ".");
    }

    private FileConversionResponse decompressGzip(StoredFile source, String sessionId) throws IOException {
        String outName = source.originalFilename().replaceFirst("(?i)\\.gz$", "");
        if (outName.equals(source.originalFilename())) {
            outName = outName + ".out";
        }
        Path outPath = storageService.allocateOutputPath(sessionId, outName);
        long total = 0;
        byte[] buf = new byte[8192];
        try (GZIPInputStream gzis = new GZIPInputStream(Files.newInputStream(source.path()));
             OutputStream out = Files.newOutputStream(outPath)) {
            int n;
            while ((n = gzis.read(buf)) > 0) {
                total += n;
                if (total > MAX_UNCOMPRESSED_BYTES) {
                    Files.deleteIfExists(outPath);
                    throw new FileConversionException("Archive exceeded maximum uncompressed size limit (200 MB).");
                }
                out.write(buf, 0, n);
            }
        }
        return buildResult(source.fileId(), outName, "txt", outPath, source.sizeBytes(), sessionId,
                "Decompressed GZIP stream.");
    }

    private FileConversionResponse inspectAndSanitizeZip(StoredFile source, String sessionId) throws IOException {
        int count = 0;
        long totalBytes = 0;
        try (ZipArchiveInputStream zis = new ZipArchiveInputStream(Files.newInputStream(source.path()))) {
            ArchiveEntry entry;
            while ((entry = zis.getNextEntry()) != null) {
                validateArchiveEntry(entry.getName());
                count++;
                if (count > MAX_ARCHIVE_ENTRIES) {
                    throw new FileConversionException("Archive exceeds max entry limit (" + MAX_ARCHIVE_ENTRIES + ").");
                }
                if (!entry.isDirectory()) {
                    totalBytes += drainCountingWithGuard(zis, totalBytes);
                }
            }
        }
        return buildResult(source.fileId(), source.originalFilename(), "zip", source.path(), source.sizeBytes(), sessionId,
                "Validated ZIP archive safely (" + count + " entries, " + FileDetectionService.formatSize(totalBytes) + " uncompressed).");
    }

    private FileConversionResponse repackArchive(StoredFile source, String target, String sessionId) throws IOException {
        String outName = replaceExtension(source.originalFilename(), target);
        Path outPath = storageService.allocateOutputPath(sessionId, outName);

        boolean outTar = "tar".equals(target) || "tar.gz".equals(target);
        boolean outGz = "tar.gz".equals(target);

        List<NamedBytes> entries = readAllSafeEntries(source);
        if (entries.isEmpty()) {
            throw new FileConversionException("Archive contains no files.");
        }

        if (outTar) {
            try (OutputStream fout = Files.newOutputStream(outPath);
                 OutputStream gz = outGz ? new GzipCompressorOutputStream(fout) : fout;
                 TarArchiveOutputStream tar = new TarArchiveOutputStream(gz)) {
                tar.setLongFileMode(TarArchiveOutputStream.LONGFILE_POSIX);
                for (NamedBytes item : entries) {
                    TarArchiveEntry entry = new TarArchiveEntry(item.name());
                    entry.setSize(item.bytes().length);
                    tar.putArchiveEntry(entry);
                    tar.write(item.bytes());
                    tar.closeArchiveEntry();
                }
                tar.finish();
            }
        } else {
            try (ZipOutputStream zos = new ZipOutputStream(Files.newOutputStream(outPath))) {
                for (NamedBytes item : entries) {
                    zos.putNextEntry(new ZipEntry(item.name()));
                    zos.write(item.bytes());
                    zos.closeEntry();
                }
            }
        }
        return buildResult(source.fileId(), outName, outGz ? "gz" : target, outPath, source.sizeBytes(), sessionId,
                "Converted " + entries.size() + " archive entry/entries to " + target.toUpperCase(Locale.ROOT) + ".");
    }

    private record NamedBytes(String name, byte[] bytes) {
    }

    private List<NamedBytes> readAllSafeEntries(StoredFile source) throws IOException {
        List<NamedBytes> list = new ArrayListWithGuard<>();
        String fmt = source.format();
        long runningTotal = 0;

        if ("7z".equals(fmt)) {
            try (SevenZFile sevenZ = SevenZFile.builder().setFile(source.path().toFile()).get()) {
                SevenZArchiveEntry entry;
                while ((entry = sevenZ.getNextEntry()) != null) {
                    if (entry.isDirectory()) continue;
                    String safeName = validateArchiveEntry(entry.getName());
                    byte[] data = readEntryWithLimit(sevenZ, runningTotal);
                    runningTotal += data.length;
                    list.add(new NamedBytes(safeName, data));
                    if (list.size() > MAX_ARCHIVE_ENTRIES) {
                        throw new FileConversionException("Archive exceeds max entry limit.");
                    }
                }
            }
            return list;
        }

        try (InputStream raw = new BufferedInputStream(Files.newInputStream(source.path()));
             InputStream maybeGz = ("tar.gz".equals(fmt) || "tgz".equals(fmt)) ? new GzipCompressorInputStream(raw) : raw;
             ArchiveInputStream<?> ais = "zip".equals(fmt)
                     ? new ZipArchiveInputStream(maybeGz)
                     : new TarArchiveInputStream(maybeGz)) {
            ArchiveEntry entry;
            while ((entry = ais.getNextEntry()) != null) {
                if (entry.isDirectory()) continue;
                String safeName = validateArchiveEntry(entry.getName());
                byte[] data = readStreamWithLimit(ais, runningTotal);
                runningTotal += data.length;
                list.add(new NamedBytes(safeName, data));
                if (list.size() > MAX_ARCHIVE_ENTRIES) {
                    throw new FileConversionException("Archive exceeds max entry limit.");
                }
            }
        }
        return list;
    }

    private String validateArchiveEntry(String rawName) {
        if (rawName == null || rawName.isBlank()) {
            throw new FileConversionException("Archive contains empty entry name.");
        }
        String normalized = rawName.replace('\\', '/');
        if (normalized.contains("..") || normalized.startsWith("/")) {
            throw new FileConversionException("ZIP Slip security violation blocked: '" + rawName + "'.");
        }
        int dot = normalized.lastIndexOf('.');
        if (dot >= 0 && dot < normalized.length() - 1) {
            String ext = normalized.substring(dot + 1).toLowerCase(Locale.ROOT);
            if (BLOCKED_EXTENSIONS.contains(ext)) {
                throw new FileConversionException("Blocked executable entry inside archive: " + rawName);
            }
        }
        return normalized;
    }

    private long drainCountingWithGuard(InputStream in, long currentTotal) throws IOException {
        byte[] buf = new byte[8192];
        long readThisEntry = 0;
        int n;
        while ((n = in.read(buf)) > 0) {
            readThisEntry += n;
            if (currentTotal + readThisEntry > MAX_UNCOMPRESSED_BYTES) {
                throw new FileConversionException("ZIP bomb protection triggered: archive exceeds 200 MB uncompressed limit.");
            }
        }
        return readThisEntry;
    }

    private byte[] readStreamWithLimit(InputStream in, long currentTotal) throws IOException {
        ByteArrayOutputStream baos = new ByteArrayOutputStream();
        byte[] buf = new byte[8192];
        int n;
        while ((n = in.read(buf)) > 0) {
            if (currentTotal + baos.size() + n > MAX_UNCOMPRESSED_BYTES) {
                throw new FileConversionException("ZIP bomb protection triggered: archive exceeds 200 MB uncompressed limit.");
            }
            baos.write(buf, 0, n);
        }
        return baos.toByteArray();
    }

    private byte[] readEntryWithLimit(SevenZFile sevenZ, long currentTotal) throws IOException {
        ByteArrayOutputStream baos = new ByteArrayOutputStream();
        byte[] buf = new byte[8192];
        int n;
        while ((n = sevenZ.read(buf)) > 0) {
            if (currentTotal + baos.size() + n > MAX_UNCOMPRESSED_BYTES) {
                throw new FileConversionException("Archive bomb protection triggered: exceeds 200 MB uncompressed limit.");
            }
            baos.write(buf, 0, n);
        }
        return baos.toByteArray();
    }

    private FileConversionResponse buildResult(
            String sourceId, String outName, String outFormat, Path outPath, long origSize, String sessionId, String message) {
        StoredFile gen = storageService.registerGeneratedFile(
                sessionId, outName, outFormat, detectionService.getMimeType(outFormat), outPath);
        long conv = gen.sizeBytes();
        boolean smaller = conv < origSize;
        long saved = Math.max(origSize - conv, 0);
        double pct = origSize > 0 && smaller ? Math.round(((double) saved / origSize) * 1000.0) / 10.0 : 0.0;
        return new FileConversionResponse(
                ConversionStatus.COMPLETED, sourceId, gen.fileId(), gen.originalFilename(),
                "/api/files/download/" + gen.fileId(), "",
                origSize, conv, saved, pct, smaller, null, null, message);
    }

    private String replaceExtension(String originalFilename, String newExt) {
        int idx = originalFilename.lastIndexOf('.');
        String base = idx > 0 ? originalFilename.substring(0, idx) : originalFilename;
        return base + "." + newExt;
    }

    private static class ArrayListWithGuard<T> extends java.util.ArrayList<T> {
    }
}
