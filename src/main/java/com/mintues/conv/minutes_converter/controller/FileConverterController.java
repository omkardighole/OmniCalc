package com.mintues.conv.minutes_converter.controller;

import com.mintues.conv.minutes_converter.config.FileConversionConfig;
import com.mintues.conv.minutes_converter.exception.FileConversionException;
import com.mintues.conv.minutes_converter.model.FileConversionRequest;
import com.mintues.conv.minutes_converter.model.FileConversionResponse;
import com.mintues.conv.minutes_converter.model.FileMetadata;
import com.mintues.conv.minutes_converter.service.ArchiveService;
import com.mintues.conv.minutes_converter.service.BinaryAvailabilityService;
import com.mintues.conv.minutes_converter.service.BinaryAvailabilityService.Capabilities;
import com.mintues.conv.minutes_converter.service.DeveloperFileService;
import com.mintues.conv.minutes_converter.service.DocumentConversionService;
import com.mintues.conv.minutes_converter.service.FileDetectionService;
import com.mintues.conv.minutes_converter.service.FileDetectionService.InspectedFileInfo;
import com.mintues.conv.minutes_converter.service.FileStorageService;
import com.mintues.conv.minutes_converter.service.FileStorageService.StoredFile;
import com.mintues.conv.minutes_converter.service.ImageConversionService;
import com.mintues.conv.minutes_converter.service.MediaConversionService;
import com.mintues.conv.minutes_converter.service.OcrService;
import com.mintues.conv.minutes_converter.service.PdfConversionService;
import com.mintues.conv.minutes_converter.service.PresentationConversionService;
import com.mintues.conv.minutes_converter.service.SpreadsheetConversionService;
import jakarta.servlet.http.HttpSession;
import java.io.IOException;
import java.nio.file.Files;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Set;
import org.springframework.core.io.InputStreamResource;
import org.springframework.core.io.Resource;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseBody;
import org.springframework.web.multipart.MultipartFile;

/**
 * Serves OmniCalc File Studio and coordinates secure file upload, detection,
 * conversion across all studio modules, batch bundling, preview, and download.
 */
@Controller
public class FileConverterController {

    private static final Set<String> IMAGE_FORMATS = Set.of("jpg", "png", "webp", "bmp", "tiff", "gif");
    private static final Set<String> DOC_FORMATS = Set.of("docx", "odt", "rtf", "txt", "html");
    private static final Set<String> SHEET_FORMATS = Set.of("xlsx", "xls", "csv", "tsv", "ods");
    private static final Set<String> DEV_FORMATS = Set.of("json", "xml", "yaml", "md", "sql", "csv", "txt", "html");
    private static final Set<String> ARCHIVE_FORMATS = Set.of("zip", "tar", "gz", "tgz", "tar.gz", "7z");
    private static final Set<String> MEDIA_FORMATS = Set.of("mp3", "wav", "ogg", "aac", "flac", "m4a", "wma", "mp4", "avi", "mkv", "mov", "webm");

    private final FileDetectionService detectionService;
    private final FileStorageService storageService;
    private final ImageConversionService imageService;
    private final PdfConversionService pdfService;
    private final DocumentConversionService documentService;
    private final SpreadsheetConversionService spreadsheetService;
    private final PresentationConversionService presentationService;
    private final DeveloperFileService developerService;
    private final MediaConversionService mediaService;
    private final ArchiveService archiveService;
    private final OcrService ocrService;
    private final BinaryAvailabilityService binaryService;
    private final FileConversionConfig config;

    public FileConverterController(
            FileDetectionService detectionService,
            FileStorageService storageService,
            ImageConversionService imageService,
            PdfConversionService pdfService,
            DocumentConversionService documentService,
            SpreadsheetConversionService spreadsheetService,
            PresentationConversionService presentationService,
            DeveloperFileService developerService,
            MediaConversionService mediaService,
            ArchiveService archiveService,
            OcrService ocrService,
            BinaryAvailabilityService binaryService,
            FileConversionConfig config) {
        this.detectionService = detectionService;
        this.storageService = storageService;
        this.imageService = imageService;
        this.pdfService = pdfService;
        this.documentService = documentService;
        this.spreadsheetService = spreadsheetService;
        this.presentationService = presentationService;
        this.developerService = developerService;
        this.mediaService = mediaService;
        this.archiveService = archiveService;
        this.ocrService = ocrService;
        this.binaryService = binaryService;
        this.config = config;
    }

    @GetMapping("/file-studio")
    public String fileStudioPage(Model model) {
        model.addAttribute("maxFileSizeLabel", FileDetectionService.formatSize(config.getMaxFileSizeBytes()));
        model.addAttribute("maxBatchFiles", config.getMaxBatchFiles());
        model.addAttribute("retentionMinutes", config.getRetentionMinutes());
        model.addAttribute("capabilities", binaryService.getCapabilities());
        return "file-studio";
    }

    @GetMapping("/api/files/capabilities")
    @ResponseBody
    public Capabilities capabilities() {
        return binaryService.getCapabilities();
    }

    @PostMapping("/api/files/upload")
    @ResponseBody
    public List<FileMetadata> uploadFiles(
            @RequestParam("files") MultipartFile[] files,
            HttpSession session) {
        if (files == null || files.length == 0) {
            throw new FileConversionException("Please select at least one file to upload.");
        }
        if (files.length > config.getMaxBatchFiles()) {
            throw new FileConversionException(
                    "Maximum " + config.getMaxBatchFiles() + " files can be uploaded per batch.");
        }

        String sessionId = session.getId();
        List<FileMetadata> uploaded = new ArrayList<>();

        for (MultipartFile file : files) {
            String safeFilename = detectionService.sanitizeAndValidateFilename(file);
            StoredFile saved = storageService.saveUploadedFile(
                    file, sessionId, safeFilename, "pending", "application/octet-stream");
            try {
                InspectedFileInfo info = detectionService.inspectSavedFile(saved.path(), safeFilename);
                storageService.updateStoredMetadata(saved.fileId(), info.format(), info.mimeType());

                String previewUrl = buildPreviewUrl(saved.fileId(), info.format(), info.encrypted());
                uploaded.add(new FileMetadata(
                        saved.fileId(),
                        info.safeFilename(),
                        info.format().toUpperCase(),
                        info.mimeType(),
                        saved.sizeBytes(),
                        FileDetectionService.formatSize(saved.sizeBytes()),
                        info.width(),
                        info.height(),
                        previewUrl,
                        info.pageCount(),
                        info.sheetCount(),
                        info.sheetNames(),
                        info.encrypted(),
                        null,
                        info.previewRows()));
            } catch (RuntimeException ex) {
                storageService.deleteFile(saved.fileId());
                throw ex;
            }
        }
        return uploaded;
    }

    @PostMapping("/api/files/convert")
    @ResponseBody
    public FileConversionResponse convertFile(
            @RequestBody FileConversionRequest request,
            HttpSession session) {
        if (request == null) {
            throw new FileConversionException("Conversion request body is required.");
        }
        String sessionId = session.getId();
        StoredFile source = storageService.getOwnedFile(request.getFileId(), sessionId);
        String src = source.format();
        String target = detectionService.normalizeFormat(request.getTargetFormat());

        if ("ocr".equals(target)) {
            return ocrService.extractTextWithOcr(source.fileId(), sessionId);
        }
        if (IMAGE_FORMATS.contains(src) && "pdf".equals(target)) {
            return pdfService.convertFormat(request, sessionId);
        }
        if (IMAGE_FORMATS.contains(src) && IMAGE_FORMATS.contains(target)) {
            return imageService.convert(request, sessionId);
        }
        if ("pdf".equals(src)) {
            return pdfService.convertFormat(request, sessionId);
        }
        if ("pptx".equals(src)) {
            return presentationService.convert(request, sessionId);
        }
        if (SHEET_FORMATS.contains(src) && (SHEET_FORMATS.contains(target) || "html".equals(target) || "pdf".equals(target) || "json".equals(target))) {
            return spreadsheetService.convert(request, sessionId);
        }
        if ("json".equals(src) && "csv".equals(target)) {
            return spreadsheetService.convert(request, sessionId);
        }
        if (DOC_FORMATS.contains(src) && Set.of("docx", "odt", "rtf", "txt", "html", "pdf").contains(target)) {
            if (("html".equals(src) && "md".equals(target)) || ("html".equals(src) && "txt".equals(target)) || ("txt".equals(src) && "html".equals(target))) {
                return developerService.convertFile(request, sessionId);
            }
            return documentService.convert(request, sessionId);
        }
        if (DEV_FORMATS.contains(src)) {
            return developerService.convertFile(request, sessionId);
        }
        if (ARCHIVE_FORMATS.contains(src)) {
            return archiveService.convertOrExtractArchive(source.fileId(), target, sessionId);
        }
        if (MEDIA_FORMATS.contains(src)) {
            return mediaService.convert(request, sessionId);
        }

        throw new FileConversionException("Unsupported conversion: " + src.toUpperCase() + " -> " + target.toUpperCase());
    }

    @PostMapping("/api/files/dev-transform")
    @ResponseBody
    public Map<String, String> transformDeveloperText(@RequestBody FileConversionRequest request) {
        if (request == null) {
            throw new FileConversionException("Request is required.");
        }
        return developerService.transformText(request.getRawText(), request.getDevOperation());
    }

    @GetMapping("/api/files/spreadsheet-preview/{fileId}")
    @ResponseBody
    public Map<String, Object> previewSpreadsheet(
            @PathVariable("fileId") String fileId,
            @RequestParam(name = "sheetIndex", required = false) Integer sheetIndex,
            HttpSession session) {
        return spreadsheetService.previewSheet(fileId, sheetIndex, session.getId());
    }

    @PostMapping("/api/files/archive/create")
    @ResponseBody
    public FileConversionResponse createArchive(
            @RequestBody FileConversionRequest request,
            HttpSession session) {
        if (request == null) {
            throw new FileConversionException("Archive request is required.");
        }
        return archiveService.createArchive(request.getFileIds(), request.getTargetFormat(), session.getId());
    }

    @PostMapping("/api/files/ocr/{fileId}")
    @ResponseBody
    public FileConversionResponse runOcr(
            @PathVariable("fileId") String fileId,
            HttpSession session) {
        return ocrService.extractTextWithOcr(fileId, session.getId());
    }

    @GetMapping("/api/files/download/{fileId}")
    public ResponseEntity<Resource> downloadFile(
            @PathVariable("fileId") String fileId,
            HttpSession session) throws IOException {
        StoredFile stored = storageService.getOwnedFile(fileId, session.getId());
        InputStreamResource resource = new InputStreamResource(Files.newInputStream(stored.path()));
        return ResponseEntity.ok()
                .header(HttpHeaders.CONTENT_DISPOSITION, "attachment; filename=\"" + stored.originalFilename() + "\"")
                .contentType(MediaType.parseMediaType(stored.mimeType()))
                .contentLength(Files.size(stored.path()))
                .body(resource);
    }

    @GetMapping("/api/files/preview/{fileId}")
    public ResponseEntity<Resource> previewFile(
            @PathVariable("fileId") String fileId,
            HttpSession session) throws IOException {
        StoredFile stored = storageService.getOwnedFile(fileId, session.getId());
        InputStreamResource resource = new InputStreamResource(Files.newInputStream(stored.path()));
        return ResponseEntity.ok()
                .header(HttpHeaders.CONTENT_DISPOSITION, "inline; filename=\"" + stored.originalFilename() + "\"")
                .contentType(MediaType.parseMediaType(stored.mimeType()))
                .contentLength(Files.size(stored.path()))
                .body(resource);
    }

    @PostMapping("/api/files/clear")
    @ResponseBody
    public Map<String, String> clearSessionFiles(HttpSession session) {
        storageService.clearSession(session.getId());
        return Map.of("status", "cleared");
    }

    private String buildPreviewUrl(String fileId, String format, boolean encrypted) {
        if ("pdf".equals(format)) {
            return encrypted ? "" : "/api/pdf/thumbnail/" + fileId;
        }
        if (IMAGE_FORMATS.contains(format)) {
            return "/api/files/preview/" + fileId;
        }
        return "";
    }
}
