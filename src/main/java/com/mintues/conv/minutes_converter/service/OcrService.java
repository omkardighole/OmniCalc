package com.mintues.conv.minutes_converter.service;

import com.mintues.conv.minutes_converter.exception.FileConversionException;
import com.mintues.conv.minutes_converter.model.ConversionStatus;
import com.mintues.conv.minutes_converter.model.FileConversionResponse;
import com.mintues.conv.minutes_converter.service.FileStorageService.StoredFile;
import java.awt.image.BufferedImage;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Set;
import java.util.concurrent.TimeUnit;
import javax.imageio.ImageIO;
import org.apache.pdfbox.Loader;
import org.apache.pdfbox.pdmodel.PDDocument;
import org.apache.pdfbox.rendering.PDFRenderer;
import org.springframework.stereotype.Service;

/**
 * Extracts OCR text from scanned PDFs and images using Tesseract when installed on the host.
 */
@Service
public class OcrService {

    private final BinaryAvailabilityService binaryService;
    private final FileStorageService storageService;
    private final FileDetectionService detectionService;

    public OcrService(
            BinaryAvailabilityService binaryService,
            FileStorageService storageService,
            FileDetectionService detectionService) {
        this.binaryService = binaryService;
        this.storageService = storageService;
        this.detectionService = detectionService;
    }

    public FileConversionResponse extractTextWithOcr(String fileId, String sessionId) {
        if (!binaryService.isTesseractAvailable()) {
            throw new FileConversionException(
                    "Tesseract OCR is not installed on this server. Install Tesseract or deploy with the included Dockerfile to run OCR on scanned documents.");
        }

        StoredFile source = storageService.getOwnedFile(fileId, sessionId);
        String fmt = source.format();
        StringBuilder extracted = new StringBuilder();

        try {
            if ("pdf".equals(fmt)) {
                try (PDDocument doc = Loader.loadPDF(source.path().toFile())) {
                    PDFRenderer renderer = new PDFRenderer(doc);
                    for (int i = 0; i < doc.getNumberOfPages(); i++) {
                        BufferedImage img = renderer.renderImageWithDPI(i, 200);
                        Path tempPng = storageService.allocateOutputPath(sessionId, "ocr_p" + (i + 1) + ".png");
                        ImageIO.write(img, "png", tempPng.toFile());
                        extracted.append("--- Page ").append(i + 1).append(" ---\n")
                                .append(runTesseractOnImage(tempPng)).append("\n");
                        Files.deleteIfExists(tempPng);
                    }
                }
            } else if (Set.of("png", "jpg", "tiff", "bmp", "webp").contains(fmt)) {
                extracted.append(runTesseractOnImage(source.path()));
            } else {
                throw new FileConversionException("OCR supports scanned PDFs and image files.");
            }
        } catch (IOException ex) {
            throw new FileConversionException("OCR failed: " + ex.getMessage(), ex);
        }

        String outName = replaceExtension(source.originalFilename(), "ocr.txt");
        Path outPath = storageService.allocateOutputPath(sessionId, outName);
        try {
            Files.writeString(outPath, extracted.toString(), StandardCharsets.UTF_8);
        } catch (IOException ex) {
            throw new FileConversionException("Failed saving OCR text output.", ex);
        }

        StoredFile gen = storageService.registerGeneratedFile(
                sessionId, outName, "txt", detectionService.getMimeType("txt"), outPath);
        return new FileConversionResponse(
                ConversionStatus.COMPLETED, source.fileId(), gen.fileId(), gen.originalFilename(),
                "/api/files/download/" + gen.fileId(), "",
                source.sizeBytes(), gen.sizeBytes(), 0, 0.0, false, null, null,
                "Extracted OCR text via Tesseract.");
    }

    private String runTesseractOnImage(Path imagePath) throws IOException {
        try {
            Process p = new ProcessBuilder(
                    binaryService.getTesseractBinary(),
                    imagePath.toString(),
                    "stdout")
                    .redirectErrorStream(false)
                    .start();
            String text = new String(p.getInputStream().readAllBytes(), StandardCharsets.UTF_8);
            boolean finished = p.waitFor(30, TimeUnit.SECONDS);
            if (!finished || p.exitValue() != 0) {
                throw new FileConversionException("Tesseract OCR execution failed.");
            }
            return text;
        } catch (InterruptedException ex) {
            Thread.currentThread().interrupt();
            throw new FileConversionException("OCR process interrupted.", ex);
        }
    }

    private String replaceExtension(String originalFilename, String newExt) {
        int idx = originalFilename.lastIndexOf('.');
        String base = idx > 0 ? originalFilename.substring(0, idx) : originalFilename;
        return base + "." + newExt;
    }
}
