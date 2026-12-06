package com.mintues.conv.minutes_converter.service;

import com.mintues.conv.minutes_converter.config.FileConversionConfig;
import com.mintues.conv.minutes_converter.exception.FileConversionException;
import java.awt.image.BufferedImage;
import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.zip.ZipEntry;
import java.util.zip.ZipFile;
import javax.imageio.ImageIO;
import org.apache.pdfbox.Loader;
import org.apache.pdfbox.pdmodel.PDDocument;
import org.apache.pdfbox.pdmodel.encryption.InvalidPasswordException;
import org.apache.poi.ss.usermodel.DataFormatter;
import org.apache.poi.ss.usermodel.Row;
import org.apache.poi.ss.usermodel.Sheet;
import org.apache.poi.ss.usermodel.Workbook;
import org.apache.poi.ss.usermodel.WorkbookFactory;
import org.springframework.stereotype.Service;
import org.springframework.web.multipart.MultipartFile;

/**
 * Validates uploaded files using extension allow-lists, executable blocking,
 * path-traversal checks, magic-byte signatures, and format-specific metadata extraction.
 */
@Service
public class FileDetectionService {

    private static final Set<String> EXECUTABLE_EXTENSIONS = Set.of(
            "exe", "bat", "cmd", "sh", "msi", "dll", "jar", "com", "scr",
            "ps1", "vbs", "vbe", "js", "jse", "wsf", "php", "py", "rb", "pl", "app"
    );

    private static final Set<String> IMAGE_EXTENSIONS = Set.of("jpg", "jpeg", "png", "webp", "bmp", "tiff", "tif", "gif", "svg");
    private static final Set<String> PDF_EXTENSIONS = Set.of("pdf");
    private static final Set<String> OFFICE_EXTENSIONS = Set.of("docx", "xlsx", "xls", "pptx", "odt", "ods", "rtf");
    private static final Set<String> TEXT_DEV_EXTENSIONS = Set.of("txt", "csv", "tsv", "json", "xml", "yaml", "yml", "md", "html", "htm", "sql");
    private static final Set<String> ARCHIVE_EXTENSIONS = Set.of("zip", "tar", "gz", "tgz", "7z");
    private static final Set<String> MEDIA_EXTENSIONS = Set.of("mp3", "wav", "ogg", "aac", "flac", "m4a", "wma", "mp4", "avi", "mkv", "mov", "webm");

    private static final Map<String, String> MIME_TYPES = Map.ofEntries(
            Map.entry("jpg", "image/jpeg"),
            Map.entry("png", "image/png"),
            Map.entry("webp", "image/webp"),
            Map.entry("bmp", "image/bmp"),
            Map.entry("tiff", "image/tiff"),
            Map.entry("gif", "image/gif"),
            Map.entry("svg", "image/svg+xml"),
            Map.entry("pdf", "application/pdf"),
            Map.entry("docx", "application/vnd.openxmlformats-officedocument.wordprocessingml.document"),
            Map.entry("xlsx", "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet"),
            Map.entry("xls", "application/vnd.ms-excel"),
            Map.entry("pptx", "application/vnd.openxmlformats-officedocument.presentationml.presentation"),
            Map.entry("odt", "application/vnd.oasis.opendocument.text"),
            Map.entry("ods", "application/vnd.oasis.opendocument.spreadsheet"),
            Map.entry("rtf", "application/rtf"),
            Map.entry("txt", "text/plain"),
            Map.entry("csv", "text/csv"),
            Map.entry("tsv", "text/tab-separated-values"),
            Map.entry("json", "application/json"),
            Map.entry("xml", "application/xml"),
            Map.entry("yaml", "application/x-yaml"),
            Map.entry("md", "text/markdown"),
            Map.entry("html", "text/html"),
            Map.entry("sql", "application/sql"),
            Map.entry("zip", "application/zip"),
            Map.entry("tar", "application/x-tar"),
            Map.entry("gz", "application/gzip"),
            Map.entry("7z", "application/x-7z-compressed"),
            Map.entry("mp3", "audio/mpeg"),
            Map.entry("wav", "audio/wav"),
            Map.entry("ogg", "audio/ogg"),
            Map.entry("aac", "audio/aac"),
            Map.entry("flac", "audio/flac"),
            Map.entry("m4a", "audio/mp4"),
            Map.entry("wma", "audio/x-ms-wma"),
            Map.entry("mp4", "video/mp4"),
            Map.entry("avi", "video/x-msvideo"),
            Map.entry("mkv", "video/x-matroska"),
            Map.entry("mov", "video/quicktime"),
            Map.entry("webm", "video/webm")
    );

    private final FileConversionConfig config;

    public FileDetectionService(FileConversionConfig config) {
        this.config = config;
    }

    public record DetectedImageInfo(
            String safeFilename,
            String format,
            String mimeType,
            int width,
            int height) {
    }

    public record InspectedFileInfo(
            String safeFilename,
            String format,
            String mimeType,
            Integer width,
            Integer height,
            Integer pageCount,
            Integer sheetCount,
            List<String> sheetNames,
            boolean encrypted,
            List<List<String>> previewRows) {
    }

    public String sanitizeAndValidateFilename(MultipartFile file) {
        if (file == null || file.isEmpty() || file.getSize() <= 0) {
            throw new FileConversionException("Uploaded file is empty.");
        }
        if (file.getSize() > config.getMaxFileSizeBytes()) {
            throw new FileConversionException("File exceeds maximum allowed size of "
                    + formatSize(config.getMaxFileSizeBytes()) + ".");
        }

        String rawName = file.getOriginalFilename();
        if (rawName == null || rawName.trim().isEmpty()) {
            throw new FileConversionException("Uploaded file must have a valid filename.");
        }
        if (rawName.contains("..") || rawName.contains("/") || rawName.contains("\\") || rawName.indexOf('\0') >= 0) {
            throw new FileConversionException("Invalid filename: path traversal characters are not allowed.");
        }

        String cleaned = rawName.trim().replaceAll("[^a-zA-Z0-9._-]", "_");
        String ext = extractExtension(cleaned);
        if (ext.isEmpty()) {
            throw new FileConversionException("File extension is required.");
        }
        if (EXECUTABLE_EXTENSIONS.contains(ext)) {
            throw new FileConversionException("Executable and script files (." + ext + ") are strictly blocked.");
        }
        if (!isSupportedExtension(ext)) {
            throw new FileConversionException("Unsupported file format '." + ext + "'.");
        }
        return cleaned;
    }

    public InspectedFileInfo inspectSavedFile(Path savedPath, String safeFilename) {
        String lowerName = safeFilename.toLowerCase(Locale.ROOT);
        String claimedExt = lowerName.endsWith(".tar.gz")
                ? "tar.gz"
                : normalizeFormat(extractExtension(safeFilename));

        if (IMAGE_EXTENSIONS.contains(claimedExt) && !"svg".equals(claimedExt)) {
            DetectedImageInfo img = inspectSavedImage(savedPath, safeFilename);
            return new InspectedFileInfo(safeFilename, img.format(), img.mimeType(),
                    img.width(), img.height(), null, null, List.of(), false, List.of());
        }

        if ("svg".equals(claimedExt)) {
            validateTextContent(savedPath, "<svg");
            return new InspectedFileInfo(safeFilename, "svg", getMimeType("svg"),
                    null, null, null, null, List.of(), false, List.of());
        }

        if (PDF_EXTENSIONS.contains(claimedExt)) {
            return inspectPdf(savedPath, safeFilename);
        }

        if (OFFICE_EXTENSIONS.contains(claimedExt)) {
            return inspectOffice(savedPath, safeFilename, claimedExt);
        }

        if (TEXT_DEV_EXTENSIONS.contains(claimedExt)) {
            validateTextContent(savedPath, null);
            List<List<String>> previewRows = ("csv".equals(claimedExt) || "tsv".equals(claimedExt))
                    ? readDelimitedPreview(savedPath, "tsv".equals(claimedExt) ? '\t' : ',')
                    : List.of();
            return new InspectedFileInfo(safeFilename, claimedExt, getMimeType(claimedExt),
                    null, null, null, null, List.of(), false, previewRows);
        }

        if (ARCHIVE_EXTENSIONS.contains(claimedExt) || "tar.gz".equals(claimedExt)) {
            validateArchiveSignature(savedPath, claimedExt);
            return new InspectedFileInfo(safeFilename, claimedExt, getMimeType("tar.gz".equals(claimedExt) ? "gz" : claimedExt),
                    null, null, null, null, List.of(), false, List.of());
        }

        if (MEDIA_EXTENSIONS.contains(claimedExt)) {
            rejectExecutableMagicBytes(savedPath);
            return new InspectedFileInfo(safeFilename, claimedExt, getMimeType(claimedExt),
                    null, null, null, null, List.of(), false, List.of());
        }

        throw new FileConversionException("Unsupported file format: " + claimedExt);
    }

    public DetectedImageInfo inspectSavedImage(Path savedPath, String safeFilename) {
        String claimedExt = normalizeImageFormat(extractExtension(safeFilename));
        String detectedFormat = detectImageFormatByMagicBytes(savedPath);

        if (detectedFormat == null) {
            throw new FileConversionException(
                    "Invalid or corrupted file content: file header does not match any supported image format.");
        }
        if (!detectedFormat.equals(claimedExt)) {
            throw new FileConversionException(
                    "File extension '." + claimedExt + "' does not match actual file content (" + detectedFormat.toUpperCase(Locale.ROOT) + ").");
        }

        try {
            BufferedImage image = ImageIO.read(savedPath.toFile());
            if (image == null || image.getWidth() <= 0 || image.getHeight() <= 0) {
                throw new FileConversionException("Unable to decode image file; it may be corrupted.");
            }
            return new DetectedImageInfo(
                    safeFilename,
                    detectedFormat,
                    MIME_TYPES.getOrDefault(detectedFormat, "application/octet-stream"),
                    image.getWidth(),
                    image.getHeight());
        } catch (IOException ex) {
            throw new FileConversionException("Malformed image file: " + ex.getMessage(), ex);
        }
    }

    private InspectedFileInfo inspectPdf(Path savedPath, String safeFilename) {
        if (!startsWithAscii(savedPath, "%PDF-")) {
            throw new FileConversionException("Invalid PDF file: missing %PDF- header signature.");
        }
        try (PDDocument doc = Loader.loadPDF(savedPath.toFile())) {
            return new InspectedFileInfo(
                    safeFilename, "pdf", getMimeType("pdf"),
                    null, null, doc.getNumberOfPages(), null, List.of(), doc.isEncrypted(), List.of());
        } catch (InvalidPasswordException ex) {
            return new InspectedFileInfo(
                    safeFilename, "pdf", getMimeType("pdf"),
                    null, null, null, null, List.of(), true, List.of());
        } catch (IOException ex) {
            throw new FileConversionException("Malformed or corrupted PDF file: " + ex.getMessage(), ex);
        }
    }

    private InspectedFileInfo inspectOffice(Path savedPath, String safeFilename, String ext) {
        if ("rtf".equals(ext)) {
            if (!startsWithAscii(savedPath, "{\\rtf")) {
                throw new FileConversionException("Invalid RTF document header.");
            }
            return new InspectedFileInfo(safeFilename, "rtf", getMimeType("rtf"),
                    null, null, null, null, List.of(), false, List.of());
        }
        if ("xls".equals(ext)) {
            if (!hasOle2Magic(savedPath)) {
                throw new FileConversionException("Invalid XLS binary spreadsheet signature.");
            }
            return inspectWorkbook(savedPath, safeFilename, ext);
        }

        // OOXML (.docx, .xlsx, .pptx) and ODF (.odt, .ods) are ZIP-based containers
        if (!hasZipMagic(savedPath)) {
            throw new FileConversionException("Invalid " + ext.toUpperCase(Locale.ROOT) + " file: expected ZIP/OOXML container.");
        }
        validateOoxmlEntries(savedPath, ext);

        if ("xlsx".equals(ext)) {
            return inspectWorkbook(savedPath, safeFilename, ext);
        }
        return new InspectedFileInfo(safeFilename, ext, getMimeType(ext),
                null, null, null, null, List.of(), false, List.of());
    }

    private InspectedFileInfo inspectWorkbook(Path savedPath, String safeFilename, String ext) {
        try (InputStream in = Files.newInputStream(savedPath);
             Workbook workbook = WorkbookFactory.create(in)) {
            int sheets = workbook.getNumberOfSheets();
            List<String> names = new ArrayList<>();
            for (int i = 0; i < sheets; i++) {
                names.add(workbook.getSheetName(i));
            }
            List<List<String>> previewRows = new ArrayList<>();
            if (sheets > 0) {
                Sheet first = workbook.getSheetAt(0);
                DataFormatter formatter = new DataFormatter();
                int maxRows = Math.min(first.getLastRowNum() + 1, 10);
                for (int r = 0; r < maxRows; r++) {
                    Row row = first.getRow(r);
                    if (row == null) continue;
                    List<String> cells = new ArrayList<>();
                    int maxCols = Math.min(row.getLastCellNum(), 12);
                    for (int c = 0; c < maxCols; c++) {
                        cells.add(formatter.formatCellValue(row.getCell(c)));
                    }
                    previewRows.add(cells);
                }
            }
            return new InspectedFileInfo(safeFilename, ext, getMimeType(ext),
                    null, null, null, sheets, names, false, previewRows);
        } catch (Exception ex) {
            throw new FileConversionException("Corrupted Excel spreadsheet: " + ex.getMessage(), ex);
        }
    }

    private void validateOoxmlEntries(Path savedPath, String ext) {
        try (ZipFile zip = new ZipFile(savedPath.toFile())) {
            boolean valid = switch (ext) {
                case "docx" -> zip.getEntry("word/document.xml") != null;
                case "xlsx" -> zip.getEntry("xl/workbook.xml") != null;
                case "pptx" -> zip.getEntry("ppt/presentation.xml") != null;
                case "odt", "ods" -> zip.getEntry("content.xml") != null;
                default -> true;
            };
            if (!valid) {
                throw new FileConversionException("File is not a valid " + ext.toUpperCase(Locale.ROOT) + " archive.");
            }
        } catch (IOException ex) {
            throw new FileConversionException("Corrupted " + ext.toUpperCase(Locale.ROOT) + " container.", ex);
        }
    }

    private void validateTextContent(Path savedPath, String requiredSubstring) {
        rejectExecutableMagicBytes(savedPath);
        try {
            byte[] head = readHead(savedPath, 4096);
            for (byte b : head) {
                if (b == 0) {
                    throw new FileConversionException("Binary null bytes detected in text file.");
                }
            }
            if (requiredSubstring != null) {
                String content = Files.readString(savedPath, StandardCharsets.UTF_8).toLowerCase(Locale.ROOT);
                if (!content.contains(requiredSubstring)) {
                    throw new FileConversionException("Missing expected " + requiredSubstring + " structure.");
                }
            }
        } catch (IOException ex) {
            throw new FileConversionException("Unable to read text file.", ex);
        }
    }

    private List<List<String>> readDelimitedPreview(Path path, char delimiter) {
        List<List<String>> rows = new ArrayList<>();
        try {
            List<String> lines = Files.readAllLines(path, StandardCharsets.UTF_8);
            for (int i = 0; i < Math.min(lines.size(), 10); i++) {
                rows.add(List.of(lines.get(i).split(java.util.regex.Pattern.quote(String.valueOf(delimiter)), -1)));
            }
        } catch (IOException ignored) {
        }
        return rows;
    }

    private void validateArchiveSignature(Path path, String ext) {
        rejectExecutableMagicBytes(path);
        boolean valid = switch (ext) {
            case "zip" -> hasZipMagic(path);
            case "gz", "tgz", "tar.gz" -> hasGzipMagic(path);
            case "7z" -> has7zMagic(path);
            case "tar" -> true; // POSIX tar header magic sits at offset 257 ("ustar") or old V7 tar
            default -> false;
        };
        if (!valid) {
            throw new FileConversionException("File signature does not match ." + ext + " archive format.");
        }
    }

    private void rejectExecutableMagicBytes(Path path) {
        byte[] head = readHead(path, 4);
        if (head.length >= 2 && head[0] == 'M' && head[1] == 'Z') {
            throw new FileConversionException("Windows PE executable content (MZ) is strictly blocked.");
        }
        if (head.length >= 4 && head[0] == 0x7F && head[1] == 'E' && head[2] == 'L' && head[3] == 'F') {
            throw new FileConversionException("ELF executable content is strictly blocked.");
        }
    }

    private boolean startsWithAscii(Path path, String prefix) {
        byte[] head = readHead(path, prefix.length());
        return head.length >= prefix.length() && new String(head, StandardCharsets.US_ASCII).startsWith(prefix);
    }

    private boolean hasZipMagic(Path path) {
        byte[] h = readHead(path, 4);
        return h.length >= 4 && h[0] == 'P' && h[1] == 'K' && (h[2] == 3 || h[2] == 5 || h[2] == 7);
    }

    private boolean hasGzipMagic(Path path) {
        byte[] h = readHead(path, 2);
        return h.length >= 2 && (h[0] & 0xFF) == 0x1F && (h[1] & 0xFF) == 0x8B;
    }

    private boolean has7zMagic(Path path) {
        byte[] h = readHead(path, 6);
        return h.length >= 6 && h[0] == 0x37 && h[1] == 0x7A && (h[2] & 0xFF) == 0xBC
                && (h[3] & 0xFF) == 0xAF && h[4] == 0x27 && h[5] == 0x1C;
    }

    private boolean hasOle2Magic(Path path) {
        byte[] h = readHead(path, 4);
        return h.length >= 4 && (h[0] & 0xFF) == 0xD0 && (h[1] & 0xFF) == 0xCF
                && (h[2] & 0xFF) == 0x11 && (h[3] & 0xFF) == 0xE0;
    }

    private byte[] readHead(Path path, int length) {
        try (InputStream in = Files.newInputStream(path)) {
            byte[] buf = new byte[length];
            int n = in.read(buf);
            if (n <= 0) return new byte[0];
            if (n < length) {
                byte[] trimmed = new byte[n];
                System.arraycopy(buf, 0, trimmed, 0, n);
                return trimmed;
            }
            return buf;
        } catch (IOException ex) {
            return new byte[0];
        }
    }

    public String normalizeImageFormat(String format) {
        return normalizeFormat(format);
    }

    public String normalizeFormat(String format) {
        if (format == null) {
            return "";
        }
        String lower = format.trim().toLowerCase(Locale.ROOT);
        return switch (lower) {
            case "jpeg" -> "jpg";
            case "tif" -> "tiff";
            case "yml" -> "yaml";
            case "htm" -> "html";
            default -> lower;
        };
    }

    public String getMimeType(String format) {
        return MIME_TYPES.getOrDefault(normalizeFormat(format), "application/octet-stream");
    }

    public static String formatSize(long bytes) {
        if (bytes < 1024) {
            return bytes + " B";
        }
        double kb = bytes / 1024.0;
        if (kb < 1024) {
            return String.format(Locale.ROOT, "%.1f KB", kb);
        }
        double mb = kb / 1024.0;
        return String.format(Locale.ROOT, "%.2f MB", mb);
    }

    private boolean isSupportedExtension(String ext) {
        return IMAGE_EXTENSIONS.contains(ext)
                || PDF_EXTENSIONS.contains(ext)
                || OFFICE_EXTENSIONS.contains(ext)
                || TEXT_DEV_EXTENSIONS.contains(ext)
                || ARCHIVE_EXTENSIONS.contains(ext)
                || MEDIA_EXTENSIONS.contains(ext);
    }

    private String detectImageFormatByMagicBytes(Path path) {
        byte[] header = readHead(path, 16);
        if (header.length < 4) {
            return null;
        }
        if ((header[0] & 0xFF) == 0xFF && (header[1] & 0xFF) == 0xD8 && (header[2] & 0xFF) == 0xFF) {
            return "jpg";
        }
        if (header.length >= 8
                && (header[0] & 0xFF) == 0x89 && header[1] == 0x50 && header[2] == 0x4E && header[3] == 0x47
                && (header[4] & 0xFF) == 0x0D && (header[5] & 0xFF) == 0x0A
                && (header[6] & 0xFF) == 0x1A && (header[7] & 0xFF) == 0x0A) {
            return "png";
        }
        if (header.length >= 12
                && new String(header, 0, 4, StandardCharsets.US_ASCII).equals("RIFF")
                && new String(header, 8, 4, StandardCharsets.US_ASCII).equals("WEBP")) {
            return "webp";
        }
        if (header[0] == 'B' && header[1] == 'M') {
            return "bmp";
        }
        if (header.length >= 6) {
            String sig = new String(header, 0, 6, StandardCharsets.US_ASCII);
            if ("GIF87a".equals(sig) || "GIF89a".equals(sig)) {
                return "gif";
            }
        }
        if ((header[0] == 0x49 && header[1] == 0x49 && header[2] == 0x2A && header[3] == 0x00)
                || (header[0] == 0x4D && header[1] == 0x4D && header[2] == 0x00 && header[3] == 0x2A)) {
            return "tiff";
        }
        return null;
    }

    private String extractExtension(String filename) {
        int idx = filename.lastIndexOf('.');
        if (idx < 0 || idx == filename.length() - 1) {
            return "";
        }
        return filename.substring(idx + 1).toLowerCase(Locale.ROOT);
    }
}
