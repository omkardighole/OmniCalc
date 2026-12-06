package com.mintues.conv.minutes_converter.service;

import com.mintues.conv.minutes_converter.exception.FileConversionException;
import com.mintues.conv.minutes_converter.model.ConversionStatus;
import com.mintues.conv.minutes_converter.model.FileConversionRequest;
import com.mintues.conv.minutes_converter.model.FileConversionResponse;
import com.mintues.conv.minutes_converter.service.FileStorageService.StoredFile;
import java.awt.Color;
import java.awt.Dimension;
import java.awt.Graphics2D;
import java.awt.RenderingHints;
import java.awt.geom.Rectangle2D;
import java.awt.image.BufferedImage;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.zip.ZipEntry;
import java.util.zip.ZipOutputStream;
import javax.imageio.ImageIO;
import org.apache.pdfbox.pdmodel.PDDocument;
import org.apache.pdfbox.pdmodel.PDPage;
import org.apache.pdfbox.pdmodel.PDPageContentStream;
import org.apache.pdfbox.pdmodel.common.PDRectangle;
import org.apache.pdfbox.pdmodel.graphics.image.LosslessFactory;
import org.apache.pdfbox.pdmodel.graphics.image.PDImageXObject;
import org.apache.poi.xslf.usermodel.XMLSlideShow;
import org.apache.poi.xslf.usermodel.XSLFShape;
import org.apache.poi.xslf.usermodel.XSLFSlide;
import org.apache.poi.xslf.usermodel.XSLFTextShape;
import org.springframework.stereotype.Service;

/**
 * Handles PowerPoint (PPTX) conversions to PNG, JPG, PDF, HTML, and TXT
 * with support for converting individual slides or the entire presentation.
 */
@Service
public class PresentationConversionService {

    private final FileStorageService storageService;
    private final FileDetectionService detectionService;

    public PresentationConversionService(
            FileStorageService storageService,
            FileDetectionService detectionService) {
        this.storageService = storageService;
        this.detectionService = detectionService;
    }

    public FileConversionResponse convert(FileConversionRequest request, String sessionId) {
        StoredFile source = storageService.getOwnedFile(request.getFileId(), sessionId);
        if (!"pptx".equals(source.format())) {
            throw new FileConversionException("Source file must be a PowerPoint (.pptx) presentation.");
        }
        String target = detectionService.normalizeFormat(request.getTargetFormat());

        try {
            return switch (target) {
                case "png", "jpg" -> pptxToImages(source, target, request.getSlideRange(), sessionId);
                case "pdf" -> pptxToPdf(source, request.getSlideRange(), sessionId);
                case "html" -> pptxToHtml(source, request.getSlideRange(), sessionId);
                case "txt" -> pptxToTxt(source, request.getSlideRange(), sessionId);
                default -> throw new FileConversionException("Unsupported PPTX target format: ." + target);
            };
        } catch (IOException ex) {
            throw new FileConversionException("Presentation conversion failed: " + ex.getMessage(), ex);
        }
    }

    private FileConversionResponse pptxToImages(
            StoredFile source, String imgFmt, String slideRange, String sessionId) throws IOException {
        try (InputStream in = Files.newInputStream(source.path());
             XMLSlideShow ppt = new XMLSlideShow(in)) {
            List<XSLFSlide> slides = ppt.getSlides();
            List<Integer> indices = parseSlideIndices(slideRange, slides.size());
            Dimension pgsize = ppt.getPageSize();

            if (indices.size() == 1) {
                BufferedImage img = renderSlide(slides.get(indices.get(0) - 1), pgsize);
                String outName = replaceExtension(source.originalFilename(), imgFmt);
                Path outPath = storageService.allocateOutputPath(sessionId, outName);
                ImageIO.write(img, imgFmt, outPath.toFile());
                return buildResult(source, outName, imgFmt, outPath, "Rendered slide " + indices.get(0) + " to " + imgFmt.toUpperCase(Locale.ROOT) + ".");
            }

            String zipName = replaceExtension(source.originalFilename(), "slides_" + imgFmt + ".zip");
            Path zipPath = storageService.allocateOutputPath(sessionId, zipName);
            try (ZipOutputStream zos = new ZipOutputStream(Files.newOutputStream(zipPath))) {
                for (int slideNum : indices) {
                    BufferedImage img = renderSlide(slides.get(slideNum - 1), pgsize);
                    zos.putNextEntry(new ZipEntry("slide_" + slideNum + "." + imgFmt));
                    ImageIO.write(img, imgFmt, zos);
                    zos.closeEntry();
                }
            }
            return buildResult(source, zipName, "zip", zipPath,
                    "Rendered " + indices.size() + " slide(s) to " + imgFmt.toUpperCase(Locale.ROOT) + " inside ZIP.");
        }
    }

    private FileConversionResponse pptxToPdf(StoredFile source, String slideRange, String sessionId) throws IOException {
        try (InputStream in = Files.newInputStream(source.path());
             XMLSlideShow ppt = new XMLSlideShow(in);
             PDDocument doc = new PDDocument()) {
            List<XSLFSlide> slides = ppt.getSlides();
            List<Integer> indices = parseSlideIndices(slideRange, slides.size());
            Dimension pgsize = ppt.getPageSize();

            for (int slideNum : indices) {
                BufferedImage img = renderSlide(slides.get(slideNum - 1), pgsize);
                PDRectangle rect = new PDRectangle(pgsize.width, pgsize.height);
                PDPage page = new PDPage(rect);
                doc.addPage(page);
                PDImageXObject pdImg = LosslessFactory.createFromImage(doc, img);
                try (PDPageContentStream cs = new PDPageContentStream(doc, page)) {
                    cs.drawImage(pdImg, 0, 0, rect.getWidth(), rect.getHeight());
                }
            }
            String outName = replaceExtension(source.originalFilename(), "pdf");
            Path outPath = storageService.allocateOutputPath(sessionId, outName);
            doc.save(outPath.toFile());
            return buildResult(source, outName, "pdf", outPath, "Converted " + indices.size() + " slide(s) to PDF.");
        }
    }

    private FileConversionResponse pptxToHtml(StoredFile source, String slideRange, String sessionId) throws IOException {
        try (InputStream in = Files.newInputStream(source.path());
             XMLSlideShow ppt = new XMLSlideShow(in)) {
            List<XSLFSlide> slides = ppt.getSlides();
            List<Integer> indices = parseSlideIndices(slideRange, slides.size());
            StringBuilder html = new StringBuilder("<!DOCTYPE html><html><head><meta charset=\"UTF-8\"><title>")
                    .append(escapeHtml(source.originalFilename())).append("</title></head><body>\n");
            for (int slideNum : indices) {
                XSLFSlide slide = slides.get(slideNum - 1);
                html.append("<section data-slide=\"").append(slideNum).append("\"><h2>Slide ")
                        .append(slideNum).append("</h2>\n");
                for (XSLFShape shape : slide.getShapes()) {
                    if (shape instanceof XSLFTextShape textShape && !textShape.getText().isBlank()) {
                        html.append("  <p>").append(escapeHtml(textShape.getText())).append("</p>\n");
                    }
                }
                html.append("</section>\n");
            }
            html.append("</body></html>");
            String outName = replaceExtension(source.originalFilename(), "html");
            Path outPath = storageService.allocateOutputPath(sessionId, outName);
            Files.writeString(outPath, html.toString(), StandardCharsets.UTF_8);
            return buildResult(source, outName, "html", outPath, "Converted " + indices.size() + " slide(s) to HTML.");
        }
    }

    private FileConversionResponse pptxToTxt(StoredFile source, String slideRange, String sessionId) throws IOException {
        try (InputStream in = Files.newInputStream(source.path());
             XMLSlideShow ppt = new XMLSlideShow(in)) {
            List<XSLFSlide> slides = ppt.getSlides();
            List<Integer> indices = parseSlideIndices(slideRange, slides.size());
            StringBuilder sb = new StringBuilder();
            for (int slideNum : indices) {
                XSLFSlide slide = slides.get(slideNum - 1);
                sb.append("=== Slide ").append(slideNum).append(" ===\n");
                for (XSLFShape shape : slide.getShapes()) {
                    if (shape instanceof XSLFTextShape textShape && !textShape.getText().isBlank()) {
                        sb.append(textShape.getText()).append('\n');
                    }
                }
                sb.append('\n');
            }
            String outName = replaceExtension(source.originalFilename(), "txt");
            Path outPath = storageService.allocateOutputPath(sessionId, outName);
            Files.writeString(outPath, sb.toString(), StandardCharsets.UTF_8);
            return buildResult(source, outName, "txt", outPath, "Extracted text from " + indices.size() + " slide(s).");
        }
    }

    private BufferedImage renderSlide(XSLFSlide slide, Dimension pgsize) {
        BufferedImage img = new BufferedImage(pgsize.width, pgsize.height, BufferedImage.TYPE_INT_RGB);
        Graphics2D graphics = img.createGraphics();
        graphics.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
        graphics.setPaint(Color.WHITE);
        graphics.fill(new Rectangle2D.Float(0, 0, pgsize.width, pgsize.height));
        slide.draw(graphics);
        graphics.dispose();
        return img;
    }

    private List<Integer> parseSlideIndices(String rangeSpec, int totalSlides) {
        if (totalSlides == 0) {
            throw new FileConversionException("Presentation contains 0 slides.");
        }
        Set<Integer> indices = new LinkedHashSet<>();
        if (rangeSpec == null || rangeSpec.isBlank()) {
            for (int i = 1; i <= totalSlides; i++) indices.add(i);
            return new ArrayList<>(indices);
        }
        for (String token : rangeSpec.split(",")) {
            String t = token.trim();
            if (t.isEmpty()) continue;
            if (t.contains("-")) {
                String[] parts = t.split("-", 2);
                int s = parseSlideNum(parts[0], totalSlides);
                int e = parseSlideNum(parts[1], totalSlides);
                for (int i = Math.min(s, e); i <= Math.max(s, e); i++) indices.add(i);
            } else {
                indices.add(parseSlideNum(t, totalSlides));
            }
        }
        if (indices.isEmpty()) {
            throw new FileConversionException("Specify valid slide numbers (1–" + totalSlides + ").");
        }
        return new ArrayList<>(indices);
    }

    private int parseSlideNum(String raw, int max) {
        try {
            int val = Integer.parseInt(raw.trim());
            if (val < 1 || val > max) {
                throw new FileConversionException("Slide " + val + " out of range (1–" + max + ").");
            }
            return val;
        } catch (NumberFormatException ex) {
            throw new FileConversionException("Invalid slide number: '" + raw + "'.");
        }
    }

    private FileConversionResponse buildResult(
            StoredFile source, String outName, String outFormat, Path outPath, String message) {
        StoredFile generated = storageService.registerGeneratedFile(
                source.sessionId(), outName, outFormat, detectionService.getMimeType(outFormat), outPath);
        long orig = source.sizeBytes();
        long conv = generated.sizeBytes();
        boolean smaller = conv < orig;
        long saved = Math.max(orig - conv, 0);
        double pct = orig > 0 && smaller ? Math.round(((double) saved / orig) * 1000.0) / 10.0 : 0.0;
        String previewUrl = Set.of("png", "jpg", "pdf").contains(outFormat)
                ? "/api/files/preview/" + generated.fileId()
                : "";
        return new FileConversionResponse(
                ConversionStatus.COMPLETED, source.fileId(), generated.fileId(), generated.originalFilename(),
                "/api/files/download/" + generated.fileId(), previewUrl,
                orig, conv, saved, pct, smaller, null, null, message);
    }

    private String replaceExtension(String originalFilename, String newExt) {
        int idx = originalFilename.lastIndexOf('.');
        String base = idx > 0 ? originalFilename.substring(0, idx) : originalFilename;
        return base + "." + newExt;
    }

    private String escapeHtml(String s) {
        return s.replace("&", "&amp;").replace("<", "&lt;").replace(">", "&gt;");
    }
}
