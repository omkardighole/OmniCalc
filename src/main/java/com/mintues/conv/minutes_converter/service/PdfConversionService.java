package com.mintues.conv.minutes_converter.service;

import com.mintues.conv.minutes_converter.config.FileConversionConfig;
import com.mintues.conv.minutes_converter.exception.FileConversionException;
import com.mintues.conv.minutes_converter.model.ConversionStatus;
import com.mintues.conv.minutes_converter.model.FileConversionRequest;
import com.mintues.conv.minutes_converter.model.FileConversionResponse;
import com.mintues.conv.minutes_converter.service.FileStorageService.StoredFile;
import java.awt.Color;
import java.awt.Dimension;
import java.awt.geom.Rectangle2D;
import java.awt.image.BufferedImage;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;
import java.util.zip.ZipEntry;
import java.util.zip.ZipOutputStream;
import javax.imageio.ImageIO;
import org.apache.pdfbox.Loader;
import org.apache.pdfbox.cos.COSName;
import org.apache.pdfbox.io.IOUtils;
import org.apache.pdfbox.multipdf.PDFMergerUtility;
import org.apache.pdfbox.pdmodel.PDDocument;
import org.apache.pdfbox.pdmodel.PDPage;
import org.apache.pdfbox.pdmodel.PDPageContentStream;
import org.apache.pdfbox.pdmodel.PDPageContentStream.AppendMode;
import org.apache.pdfbox.pdmodel.PDResources;
import org.apache.pdfbox.pdmodel.common.PDRectangle;
import org.apache.pdfbox.pdmodel.encryption.AccessPermission;
import org.apache.pdfbox.pdmodel.encryption.InvalidPasswordException;
import org.apache.pdfbox.pdmodel.encryption.StandardProtectionPolicy;
import org.apache.pdfbox.pdmodel.font.PDType1Font;
import org.apache.pdfbox.pdmodel.font.Standard14Fonts.FontName;
import org.apache.pdfbox.pdmodel.graphics.PDXObject;
import org.apache.pdfbox.pdmodel.graphics.image.JPEGFactory;
import org.apache.pdfbox.pdmodel.graphics.image.LosslessFactory;
import org.apache.pdfbox.pdmodel.graphics.image.PDImageXObject;
import org.apache.pdfbox.pdmodel.graphics.state.PDExtendedGraphicsState;
import org.apache.pdfbox.rendering.PDFRenderer;
import org.apache.pdfbox.text.PDFTextStripper;
import org.apache.pdfbox.util.Matrix;
import org.apache.poi.ss.usermodel.Row;
import org.apache.poi.ss.usermodel.Sheet;
import org.apache.poi.xssf.usermodel.XSSFWorkbook;
import org.apache.poi.xslf.usermodel.XMLSlideShow;
import org.apache.poi.xslf.usermodel.XSLFPictureData;
import org.apache.poi.xslf.usermodel.XSLFPictureShape;
import org.apache.poi.xslf.usermodel.XSLFSlide;
import org.apache.poi.xwpf.usermodel.XWPFDocument;
import org.apache.poi.xwpf.usermodel.XWPFParagraph;
import org.jsoup.Jsoup;
import org.springframework.stereotype.Service;

/**
 * Handles all PDF conversions (to/from DOCX, XLSX, PPTX, JPG, PNG, TXT, HTML, CSV)
 * and all PDF Document Studio operations using Apache PDFBox 3.x and Apache POI.
 */
@Service
public class PdfConversionService {

    private final FileStorageService storageService;
    private final FileDetectionService detectionService;
    private final FileConversionConfig config;
    private final ExecutorService executorService;

    public PdfConversionService(
            FileStorageService storageService,
            FileDetectionService detectionService,
            FileConversionConfig config,
            ExecutorService fileConversionExecutor) {
        this.storageService = storageService;
        this.detectionService = detectionService;
        this.config = config;
        this.executorService = fileConversionExecutor;
    }

    public FileConversionResponse convertFormat(FileConversionRequest request, String sessionId) {
        StoredFile source = storageService.getOwnedFile(request.getFileId(), sessionId);
        String target = detectionService.normalizeFormat(request.getTargetFormat());
        return runWithTimeout(() -> executeFormatConversion(source, target, request, sessionId));
    }

    public FileConversionResponse performStudioOperation(FileConversionRequest request, String sessionId) {
        String op = request.getPdfOperation() == null ? "" : request.getPdfOperation().trim().toUpperCase(Locale.ROOT);
        if (op.isEmpty()) {
            throw new FileConversionException("PDF operation is required.");
        }
        return runWithTimeout(() -> executeStudioOperation(op, request, sessionId));
    }

    public byte[] renderFirstPageThumbnail(String fileId, String sessionId) {
        StoredFile source = storageService.getOwnedFile(fileId, sessionId);
        try (PDDocument doc = Loader.loadPDF(source.path().toFile())) {
            if (doc.getNumberOfPages() == 0) {
                throw new FileConversionException("PDF has 0 pages.");
            }
            PDFRenderer renderer = new PDFRenderer(doc);
            BufferedImage img = renderer.renderImageWithDPI(0, 110);
            ByteArrayOutputStream baos = new ByteArrayOutputStream();
            ImageIO.write(img, "png", baos);
            return baos.toByteArray();
        } catch (InvalidPasswordException ex) {
            throw new FileConversionException("PDF is password-protected; unlock it before previewing.");
        } catch (IOException ex) {
            throw new FileConversionException("Unable to render PDF thumbnail: " + ex.getMessage(), ex);
        }
    }

    private FileConversionResponse runWithTimeout(java.util.concurrent.Callable<FileConversionResponse> task) {
        Future<FileConversionResponse> future = executorService.submit(task);
        try {
            return future.get(config.getConversionTimeoutSeconds(), TimeUnit.SECONDS);
        } catch (TimeoutException ex) {
            future.cancel(true);
            throw new FileConversionException("PDF processing timed out.");
        } catch (InterruptedException ex) {
            Thread.currentThread().interrupt();
            throw new FileConversionException("PDF processing was interrupted.", ex);
        } catch (ExecutionException ex) {
            if (ex.getCause() instanceof FileConversionException fce) {
                throw fce;
            }
            throw new FileConversionException("PDF processing failed: " + ex.getCause().getMessage(), ex.getCause());
        }
    }

    private FileConversionResponse executeFormatConversion(
            StoredFile source, String target, FileConversionRequest req, String sessionId) throws IOException {
        String sourceFmt = source.format();

        // Image / Text / HTML -> PDF
        if ("pdf".equals(target)) {
            if (Set.of("jpg", "png", "webp", "bmp", "tiff").contains(sourceFmt)) {
                return imageToPdf(source, sessionId);
            }
            if ("txt".equals(sourceFmt)) {
                String text = Files.readString(source.path(), StandardCharsets.UTF_8);
                return textToPdf(source, text, sessionId);
            }
            if ("html".equals(sourceFmt)) {
                String html = Files.readString(source.path(), StandardCharsets.UTF_8);
                String text = Jsoup.parse(html).text();
                return textToPdf(source, text, sessionId);
            }
            throw new FileConversionException("Cannot convert ." + sourceFmt + " directly via PdfConversionService.");
        }

        if (!"pdf".equals(sourceFmt)) {
            throw new FileConversionException("Source file must be a PDF for target format ." + target);
        }

        return switch (target) {
            case "png", "jpg" -> pdfToImages(source, target, sessionId);
            case "txt" -> pdfToText(source, sessionId);
            case "html" -> pdfToHtml(source, sessionId);
            case "csv" -> pdfToCsv(source, sessionId);
            case "docx" -> pdfToDocx(source, sessionId);
            case "xlsx" -> pdfToXlsx(source, sessionId);
            case "pptx" -> pdfToPptx(source, sessionId);
            default -> throw new FileConversionException("Unsupported PDF target format: ." + target);
        };
    }

    private FileConversionResponse executeStudioOperation(
            String op, FileConversionRequest req, String sessionId) throws IOException {
        if ("MERGE".equals(op)) {
            return mergePdfs(req, sessionId);
        }

        StoredFile source = storageService.getOwnedFile(req.getFileId(), sessionId);
        if (!"pdf".equals(source.format())) {
            throw new FileConversionException("Selected file must be a PDF.");
        }

        return switch (op) {
            case "SPLIT" -> splitPdf(source, req.getPageRange(), sessionId);
            case "EXTRACT_PAGES" -> extractOrReorderPages(source, req.getPageRange(), false, sessionId);
            case "REMOVE_PAGES" -> removePages(source, req.getPageRange(), sessionId);
            case "REORDER_PAGES" -> extractOrReorderPages(source, req.getPageRange(), true, sessionId);
            case "ROTATE" -> rotatePages(source, req.getRotateDegrees(), req.getPageRange(), sessionId);
            case "COMPRESS" -> compressPdf(source, req.getQuality(), sessionId);
            case "PAGE_NUMBERS" -> addPageNumbers(source, sessionId);
            case "TEXT_WATERMARK" -> addTextWatermark(source, req.getWatermarkText(), sessionId);
            case "IMAGE_WATERMARK" -> addImageWatermark(source, req.getWatermarkImageFileId(), sessionId);
            case "PROTECT" -> protectPdf(source, req.getPassword(), sessionId);
            case "UNLOCK" -> unlockPdf(source, req.getPassword(), sessionId);
            case "EXTRACT_TEXT" -> pdfToText(source, sessionId);
            case "EXTRACT_IMAGES" -> extractEmbeddedImages(source, sessionId);
            case "EXTRACT_TABLES" -> pdfToCsv(source, sessionId);
            case "ADD_BLANK_PAGES" -> addBlankPages(source, req.getBlankPageAfter(), req.getBlankPageCount(), sessionId);
            default -> throw new FileConversionException("Unsupported PDF Studio operation: " + op);
        };
    }

    private FileConversionResponse imageToPdf(StoredFile source, String sessionId) throws IOException {
        BufferedImage img = ImageIO.read(source.path().toFile());
        if (img == null) {
            throw new FileConversionException("Unable to decode image for PDF creation.");
        }
        String outName = replaceExtension(source.originalFilename(), "pdf");
        Path outPath = storageService.allocateOutputPath(sessionId, outName);

        try (PDDocument doc = new PDDocument()) {
            PDPage page = new PDPage(PDRectangle.A4);
            doc.addPage(page);
            PDImageXObject pdImg = LosslessFactory.createFromImage(doc, img);

            float margin = 36f;
            float maxW = page.getMediaBox().getWidth() - (margin * 2);
            float maxH = page.getMediaBox().getHeight() - (margin * 2);
            float scale = Math.min(maxW / img.getWidth(), maxH / img.getHeight());
            float drawW = img.getWidth() * scale;
            float drawH = img.getHeight() * scale;
            float x = (page.getMediaBox().getWidth() - drawW) / 2f;
            float y = (page.getMediaBox().getHeight() - drawH) / 2f;

            try (PDPageContentStream cs = new PDPageContentStream(doc, page)) {
                cs.drawImage(pdImg, x, y, drawW, drawH);
            }
            doc.save(outPath.toFile());
        }
        return buildResult(source, outName, "pdf", outPath, "Converted image to A4 PDF.");
    }

    public FileConversionResponse writeTextToPdf(StoredFile source, String text, String sessionId) throws IOException {
        return textToPdf(source, text, sessionId);
    }

    private FileConversionResponse textToPdf(StoredFile source, String text, String sessionId) throws IOException {
        String outName = replaceExtension(source.originalFilename(), "pdf");
        Path outPath = storageService.allocateOutputPath(sessionId, outName);

        try (PDDocument doc = new PDDocument()) {
            PDType1Font font = new PDType1Font(FontName.HELVETICA);
            float fontSize = 11f;
            float leading = 15f;
            float margin = 50f;

            PDPage page = new PDPage(PDRectangle.A4);
            doc.addPage(page);
            float maxWidth = page.getMediaBox().getWidth() - 2 * margin;
            float y = page.getMediaBox().getHeight() - margin;

            PDPageContentStream cs = new PDPageContentStream(doc, page);
            cs.setFont(font, fontSize);
            cs.beginText();
            cs.newLineAtOffset(margin, y);

            String[] paragraphs = (text == null ? "" : text).replace("\r\n", "\n").split("\n");
            for (String para : paragraphs) {
                List<String> lines = wrapLine(sanitizePdfText(para), font, fontSize, maxWidth);
                for (String line : lines) {
                    if (y < margin + leading) {
                        cs.endText();
                        cs.close();
                        page = new PDPage(PDRectangle.A4);
                        doc.addPage(page);
                        y = page.getMediaBox().getHeight() - margin;
                        cs = new PDPageContentStream(doc, page);
                        cs.setFont(font, fontSize);
                        cs.beginText();
                        cs.newLineAtOffset(margin, y);
                    }
                    cs.showText(line);
                    cs.newLineAtOffset(0, -leading);
                    y -= leading;
                }
            }
            cs.endText();
            cs.close();
            doc.save(outPath.toFile());
        }
        return buildResult(source, outName, "pdf", outPath, "Converted text content to PDF.");
    }

    private FileConversionResponse pdfToImages(StoredFile source, String imgFormat, String sessionId) throws IOException {
        try (PDDocument doc = loadUnencrypted(source)) {
            int pages = doc.getNumberOfPages();
            if (pages == 0) {
                throw new FileConversionException("PDF contains 0 pages.");
            }
            PDFRenderer renderer = new PDFRenderer(doc);
            if (pages == 1) {
                BufferedImage img = renderer.renderImageWithDPI(0, 150);
                String outName = replaceExtension(source.originalFilename(), imgFormat);
                Path outPath = storageService.allocateOutputPath(sessionId, outName);
                ImageIO.write(img, imgFormat, outPath.toFile());
                return buildResult(source, outName, imgFormat, outPath, "Rendered 1 PDF page to " + imgFormat.toUpperCase(Locale.ROOT) + ".");
            }

            String zipName = replaceExtension(source.originalFilename(), "pages_" + imgFormat + ".zip");
            Path zipPath = storageService.allocateOutputPath(sessionId, zipName);
            try (ZipOutputStream zos = new ZipOutputStream(Files.newOutputStream(zipPath))) {
                for (int i = 0; i < pages; i++) {
                    BufferedImage img = renderer.renderImageWithDPI(i, 150);
                    zos.putNextEntry(new ZipEntry("page_" + (i + 1) + "." + imgFormat));
                    ImageIO.write(img, imgFormat, zos);
                    zos.closeEntry();
                }
            }
            return buildResult(source, zipName, "zip", zipPath,
                    "Rendered " + pages + " PDF pages to " + imgFormat.toUpperCase(Locale.ROOT) + " images inside ZIP.");
        }
    }

    private FileConversionResponse pdfToText(StoredFile source, String sessionId) throws IOException {
        try (PDDocument doc = loadUnencrypted(source)) {
            PDFTextStripper stripper = new PDFTextStripper();
            String text = stripper.getText(doc);
            String outName = replaceExtension(source.originalFilename(), "txt");
            Path outPath = storageService.allocateOutputPath(sessionId, outName);
            Files.writeString(outPath, text, StandardCharsets.UTF_8);
            return buildResult(source, outName, "txt", outPath, "Extracted text from " + doc.getNumberOfPages() + " page(s).");
        }
    }

    private FileConversionResponse pdfToHtml(StoredFile source, String sessionId) throws IOException {
        try (PDDocument doc = loadUnencrypted(source)) {
            PDFTextStripper stripper = new PDFTextStripper();
            StringBuilder html = new StringBuilder("<!DOCTYPE html><html><head><meta charset=\"UTF-8\"><title>")
                    .append(escapeHtml(source.originalFilename())).append("</title></head><body>\n");
            for (int p = 1; p <= doc.getNumberOfPages(); p++) {
                stripper.setStartPage(p);
                stripper.setEndPage(p);
                html.append("<section data-page=\"").append(p).append("\">\n");
                for (String line : stripper.getText(doc).split("\\R")) {
                    if (!line.trim().isEmpty()) {
                        html.append("  <p>").append(escapeHtml(line.trim())).append("</p>\n");
                    }
                }
                html.append("</section>\n");
            }
            html.append("</body></html>");

            String outName = replaceExtension(source.originalFilename(), "html");
            Path outPath = storageService.allocateOutputPath(sessionId, outName);
            Files.writeString(outPath, html.toString(), StandardCharsets.UTF_8);
            return buildResult(source, outName, "html", outPath, "Converted PDF text structure to HTML.");
        }
    }

    private FileConversionResponse pdfToCsv(StoredFile source, String sessionId) throws IOException {
        try (PDDocument doc = loadUnencrypted(source)) {
            PDFTextStripper stripper = new PDFTextStripper();
            String text = stripper.getText(doc);
            StringBuilder csv = new StringBuilder();
            for (String line : text.split("\\R")) {
                String trimmed = line.trim();
                if (trimmed.isEmpty()) continue;
                String[] cells = trimmed.split("\\s{2,}|\\t+");
                for (int i = 0; i < cells.length; i++) {
                    if (i > 0) csv.append(',');
                    csv.append(escapeCsv(cells[i].trim()));
                }
                csv.append('\n');
            }
            String outName = replaceExtension(source.originalFilename(), "csv");
            Path outPath = storageService.allocateOutputPath(sessionId, outName);
            Files.writeString(outPath, csv.toString(), StandardCharsets.UTF_8);
            return buildResult(source, outName, "csv", outPath,
                    "Extracted tabular rows heuristically by column spacing into CSV.");
        }
    }

    private FileConversionResponse pdfToDocx(StoredFile source, String sessionId) throws IOException {
        try (PDDocument doc = loadUnencrypted(source);
             XWPFDocument docx = new XWPFDocument()) {
            PDFTextStripper stripper = new PDFTextStripper();
            String text = stripper.getText(doc);
            for (String line : text.split("\\R")) {
                XWPFParagraph p = docx.createParagraph();
                p.createRun().setText(line);
            }
            String outName = replaceExtension(source.originalFilename(), "docx");
            Path outPath = storageService.allocateOutputPath(sessionId, outName);
            try (var out = Files.newOutputStream(outPath)) {
                docx.write(out);
            }
            return buildResult(source, outName, "docx", outPath,
                    "Converted PDF text into editable DOCX paragraphs (complex multi-column layouts may simplify).");
        }
    }

    private FileConversionResponse pdfToXlsx(StoredFile source, String sessionId) throws IOException {
        try (PDDocument doc = loadUnencrypted(source);
             XSSFWorkbook wb = new XSSFWorkbook()) {
            Sheet sheet = wb.createSheet("Extracted PDF");
            PDFTextStripper stripper = new PDFTextStripper();
            int rowIdx = 0;
            for (String line : stripper.getText(doc).split("\\R")) {
                String trimmed = line.trim();
                if (trimmed.isEmpty()) continue;
                Row row = sheet.createRow(rowIdx++);
                String[] cells = trimmed.split("\\s{2,}|\\t+");
                for (int c = 0; c < cells.length; c++) {
                    row.createCell(c).setCellValue(cells[c].trim());
                }
            }
            String outName = replaceExtension(source.originalFilename(), "xlsx");
            Path outPath = storageService.allocateOutputPath(sessionId, outName);
            try (var out = Files.newOutputStream(outPath)) {
                wb.write(out);
            }
            return buildResult(source, outName, "xlsx", outPath, "Extracted PDF text rows into Excel XLSX.");
        }
    }

    private FileConversionResponse pdfToPptx(StoredFile source, String sessionId) throws IOException {
        try (PDDocument doc = loadUnencrypted(source);
             XMLSlideShow pptx = new XMLSlideShow()) {
            PDFRenderer renderer = new PDFRenderer(doc);
            pptx.setPageSize(new Dimension(960, 540));

            for (int i = 0; i < doc.getNumberOfPages(); i++) {
                BufferedImage img = renderer.renderImageWithDPI(i, 150);
                ByteArrayOutputStream baos = new ByteArrayOutputStream();
                ImageIO.write(img, "png", baos);
                XSLFPictureData picData = pptx.addPicture(baos.toByteArray(), XSLFPictureData.PictureType.PNG);
                XSLFSlide slide = pptx.createSlide();
                XSLFPictureShape pic = slide.createPicture(picData);
                pic.setAnchor(new Rectangle2D.Double(0, 0, 960, 540));
            }

            String outName = replaceExtension(source.originalFilename(), "pptx");
            Path outPath = storageService.allocateOutputPath(sessionId, outName);
            try (var out = Files.newOutputStream(outPath)) {
                pptx.write(out);
            }
            return buildResult(source, outName, "pptx", outPath,
                    "Converted " + doc.getNumberOfPages() + " PDF page(s) into PowerPoint slides.");
        }
    }

    private FileConversionResponse mergePdfs(FileConversionRequest req, String sessionId) throws IOException {
        List<String> ids = req.getFileIds();
        if (ids == null || ids.size() < 2) {
            throw new FileConversionException("Select at least 2 PDF files to merge.");
        }
        PDFMergerUtility merger = new PDFMergerUtility();
        long totalOriginal = 0;
        StoredFile first = null;
        for (String id : ids) {
            StoredFile sf = storageService.getOwnedFile(id, sessionId);
            if (!"pdf".equals(sf.format())) {
                throw new FileConversionException("All files to merge must be PDFs.");
            }
            if (first == null) first = sf;
            totalOriginal += sf.sizeBytes();
            merger.addSource(sf.path().toFile());
        }
        String outName = "merged_document.pdf";
        Path outPath = storageService.allocateOutputPath(sessionId, outName);
        merger.setDestinationFileName(outPath.toString());
        merger.mergeDocuments(IOUtils.createTempFileOnlyStreamCache());

        StoredFile gen = storageService.registerGeneratedFile(sessionId, outName, "pdf", "application/pdf", outPath);
        return buildCustomResult(first.fileId(), gen, totalOriginal, "Merged " + ids.size() + " PDF files.");
    }

    private FileConversionResponse splitPdf(StoredFile source, String rangeSpec, String sessionId) throws IOException {
        try (PDDocument doc = loadUnencrypted(source)) {
            int total = doc.getNumberOfPages();
            List<List<Integer>> groups = parseSplitGroups(rangeSpec, total);

            String zipName = replaceExtension(source.originalFilename(), "split.zip");
            Path zipPath = storageService.allocateOutputPath(sessionId, zipName);
            try (ZipOutputStream zos = new ZipOutputStream(Files.newOutputStream(zipPath))) {
                int part = 1;
                for (List<Integer> group : groups) {
                    try (PDDocument partDoc = new PDDocument()) {
                        for (int pageNum : group) {
                            partDoc.importPage(doc.getPage(pageNum - 1));
                        }
                        ByteArrayOutputStream baos = new ByteArrayOutputStream();
                        partDoc.save(baos);
                        zos.putNextEntry(new ZipEntry("part_" + part++ + ".pdf"));
                        zos.write(baos.toByteArray());
                        zos.closeEntry();
                    }
                }
            }
            return buildResult(source, zipName, "zip", zipPath,
                    "Split PDF into " + groups.size() + " document(s) inside ZIP.");
        }
    }

    private FileConversionResponse extractOrReorderPages(
            StoredFile source, String rangeSpec, boolean reorder, String sessionId) throws IOException {
        try (PDDocument doc = loadUnencrypted(source);
             PDDocument outDoc = new PDDocument()) {
            List<Integer> pages = parsePageList(rangeSpec, doc.getNumberOfPages(), !reorder);
            if (pages.isEmpty()) {
                throw new FileConversionException("Specify page numbers/ranges (e.g. 1,3-4).");
            }
            for (int p : pages) {
                outDoc.importPage(doc.getPage(p - 1));
            }
            String outName = replaceExtension(source.originalFilename(), (reorder ? "reordered" : "extracted") + ".pdf");
            Path outPath = storageService.allocateOutputPath(sessionId, outName);
            outDoc.save(outPath.toFile());
            return buildResult(source, outName, "pdf", outPath,
                    (reorder ? "Reordered " : "Extracted ") + pages.size() + " page(s).");
        }
    }

    private FileConversionResponse removePages(StoredFile source, String rangeSpec, String sessionId) throws IOException {
        try (PDDocument doc = loadUnencrypted(source);
             PDDocument outDoc = new PDDocument()) {
            int total = doc.getNumberOfPages();
            Set<Integer> toRemove = new LinkedHashSet<>(parsePageList(rangeSpec, total, true));
            if (toRemove.isEmpty() || toRemove.size() >= total) {
                throw new FileConversionException("Cannot remove all pages; keep at least 1 page.");
            }
            for (int p = 1; p <= total; p++) {
                if (!toRemove.contains(p)) {
                    outDoc.importPage(doc.getPage(p - 1));
                }
            }
            String outName = replaceExtension(source.originalFilename(), "trimmed.pdf");
            Path outPath = storageService.allocateOutputPath(sessionId, outName);
            outDoc.save(outPath.toFile());
            return buildResult(source, outName, "pdf", outPath,
                    "Removed " + toRemove.size() + " page(s); " + outDoc.getNumberOfPages() + " remaining.");
        }
    }

    private FileConversionResponse rotatePages(
            StoredFile source, Integer degreesObj, String rangeSpec, String sessionId) throws IOException {
        int degrees = degreesObj == null ? 90 : degreesObj;
        if (degrees != 90 && degrees != 180 && degrees != 270) {
            throw new FileConversionException("Rotation angle must be 90, 180, or 270 degrees.");
        }
        try (PDDocument doc = loadUnencrypted(source)) {
            int total = doc.getNumberOfPages();
            Set<Integer> targets = (rangeSpec == null || rangeSpec.isBlank())
                    ? allPagesSet(total)
                    : new LinkedHashSet<>(parsePageList(rangeSpec, total, true));
            for (int p : targets) {
                PDPage page = doc.getPage(p - 1);
                page.setRotation((page.getRotation() + degrees) % 360);
            }
            String outName = replaceExtension(source.originalFilename(), "rotated.pdf");
            Path outPath = storageService.allocateOutputPath(sessionId, outName);
            doc.save(outPath.toFile());
            return buildResult(source, outName, "pdf", outPath,
                    "Rotated " + targets.size() + " page(s) by " + degrees + "°.");
        }
    }

    private FileConversionResponse compressPdf(StoredFile source, Integer qualityObj, String sessionId) throws IOException {
        int quality = qualityObj == null ? 65 : Math.max(10, Math.min(95, qualityObj));
        try (PDDocument doc = loadUnencrypted(source)) {
            for (PDPage page : doc.getPages()) {
                PDResources res = page.getResources();
                if (res == null) continue;
                for (COSName name : res.getXObjectNames()) {
                    PDXObject xobj = res.getXObject(name);
                    if (xobj instanceof PDImageXObject imgObj) {
                        BufferedImage bi = imgObj.getImage();
                        if (bi != null) {
                            PDImageXObject recompressed = JPEGFactory.createFromImage(doc, bi, quality / 100f);
                            res.put(name, recompressed);
                        }
                    }
                }
            }
            String outName = replaceExtension(source.originalFilename(), "compressed.pdf");
            Path outPath = storageService.allocateOutputPath(sessionId, outName);
            doc.save(outPath.toFile());
            return buildResult(source, outName, "pdf", outPath,
                    "Optimized embedded images at " + quality + "% JPEG quality.");
        }
    }

    private FileConversionResponse addPageNumbers(StoredFile source, String sessionId) throws IOException {
        try (PDDocument doc = loadUnencrypted(source)) {
            int total = doc.getNumberOfPages();
            PDType1Font font = new PDType1Font(FontName.HELVETICA);
            for (int i = 0; i < total; i++) {
                PDPage page = doc.getPage(i);
                String label = "Page " + (i + 1) + " of " + total;
                float textWidth = font.getStringWidth(label) / 1000f * 10f;
                float x = (page.getMediaBox().getWidth() - textWidth) / 2f;
                try (PDPageContentStream cs = new PDPageContentStream(doc, page, AppendMode.APPEND, true, true)) {
                    cs.beginText();
                    cs.setFont(font, 10f);
                    cs.setNonStrokingColor(Color.DARK_GRAY);
                    cs.newLineAtOffset(x, 20f);
                    cs.showText(label);
                    cs.endText();
                }
            }
            String outName = replaceExtension(source.originalFilename(), "numbered.pdf");
            Path outPath = storageService.allocateOutputPath(sessionId, outName);
            doc.save(outPath.toFile());
            return buildResult(source, outName, "pdf", outPath, "Added page numbers to " + total + " page(s).");
        }
    }

    private FileConversionResponse addTextWatermark(
            StoredFile source, String watermarkText, String sessionId) throws IOException {
        if (watermarkText == null || watermarkText.isBlank()) {
            throw new FileConversionException("Watermark text is required.");
        }
        String safeText = sanitizePdfText(watermarkText.trim());
        try (PDDocument doc = loadUnencrypted(source)) {
            PDType1Font font = new PDType1Font(FontName.HELVETICA_BOLD);
            PDExtendedGraphicsState gs = new PDExtendedGraphicsState();
            gs.setNonStrokingAlphaConstant(0.25f);

            for (PDPage page : doc.getPages()) {
                PDRectangle box = page.getMediaBox();
                try (PDPageContentStream cs = new PDPageContentStream(doc, page, AppendMode.APPEND, true, true)) {
                    cs.setGraphicsStateParameters(gs);
                    cs.setFont(font, 42f);
                    cs.setNonStrokingColor(Color.GRAY);
                    cs.beginText();
                    Matrix rot = Matrix.getRotateInstance(Math.toRadians(45),
                            box.getWidth() * 0.22f, box.getHeight() * 0.35f);
                    cs.setTextMatrix(rot);
                    cs.showText(safeText);
                    cs.endText();
                }
            }
            String outName = replaceExtension(source.originalFilename(), "watermarked.pdf");
            Path outPath = storageService.allocateOutputPath(sessionId, outName);
            doc.save(outPath.toFile());
            return buildResult(source, outName, "pdf", outPath, "Applied text watermark across all pages.");
        }
    }

    private FileConversionResponse addImageWatermark(
            StoredFile source, String watermarkImageFileId, String sessionId) throws IOException {
        StoredFile imgFile = storageService.getOwnedFile(watermarkImageFileId, sessionId);
        BufferedImage bi = ImageIO.read(imgFile.path().toFile());
        if (bi == null) {
            throw new FileConversionException("Watermark image file is invalid.");
        }
        try (PDDocument doc = loadUnencrypted(source)) {
            PDImageXObject pdImg = LosslessFactory.createFromImage(doc, bi);
            PDExtendedGraphicsState gs = new PDExtendedGraphicsState();
            gs.setNonStrokingAlphaConstant(0.25f);

            for (PDPage page : doc.getPages()) {
                PDRectangle box = page.getMediaBox();
                float w = box.getWidth() * 0.35f;
                float h = w * ((float) bi.getHeight() / bi.getWidth());
                float x = (box.getWidth() - w) / 2f;
                float y = (box.getHeight() - h) / 2f;
                try (PDPageContentStream cs = new PDPageContentStream(doc, page, AppendMode.APPEND, true, true)) {
                    cs.setGraphicsStateParameters(gs);
                    cs.drawImage(pdImg, x, y, w, h);
                }
            }
            String outName = replaceExtension(source.originalFilename(), "img_watermarked.pdf");
            Path outPath = storageService.allocateOutputPath(sessionId, outName);
            doc.save(outPath.toFile());
            return buildResult(source, outName, "pdf", outPath, "Applied image watermark across all pages.");
        }
    }

    private FileConversionResponse protectPdf(StoredFile source, String password, String sessionId) throws IOException {
        if (password == null || password.isBlank()) {
            throw new FileConversionException("A non-empty password is required to protect the PDF.");
        }
        try (PDDocument doc = loadUnencrypted(source)) {
            AccessPermission ap = new AccessPermission();
            StandardProtectionPolicy policy = new StandardProtectionPolicy(password, password, ap);
            policy.setEncryptionKeyLength(128);
            doc.protect(policy);

            String outName = replaceExtension(source.originalFilename(), "protected.pdf");
            Path outPath = storageService.allocateOutputPath(sessionId, outName);
            doc.save(outPath.toFile());
            return buildResult(source, outName, "pdf", outPath, "Protected PDF with 128-bit AES encryption.");
        }
    }

    private FileConversionResponse unlockPdf(StoredFile source, String password, String sessionId) throws IOException {
        if (password == null || password.isEmpty()) {
            throw new FileConversionException("Current PDF password is required to remove protection.");
        }
        try (PDDocument doc = Loader.loadPDF(source.path().toFile(), password)) {
            doc.setAllSecurityToBeRemoved(true);
            String outName = replaceExtension(source.originalFilename(), "unlocked.pdf");
            Path outPath = storageService.allocateOutputPath(sessionId, outName);
            doc.save(outPath.toFile());
            return buildResult(source, outName, "pdf", outPath, "Removed password protection with verified credentials.");
        } catch (InvalidPasswordException ex) {
            throw new FileConversionException("Incorrect PDF password. Cannot remove encryption without valid authorization.");
        }
    }

    private FileConversionResponse extractEmbeddedImages(StoredFile source, String sessionId) throws IOException {
        try (PDDocument doc = loadUnencrypted(source)) {
            String zipName = replaceExtension(source.originalFilename(), "images.zip");
            Path zipPath = storageService.allocateOutputPath(sessionId, zipName);
            int count = 0;

            try (ZipOutputStream zos = new ZipOutputStream(Files.newOutputStream(zipPath))) {
                int pageNum = 1;
                for (PDPage page : doc.getPages()) {
                    PDResources res = page.getResources();
                    if (res != null) {
                        for (COSName name : res.getXObjectNames()) {
                            PDXObject xobj = res.getXObject(name);
                            if (xobj instanceof PDImageXObject imgObj) {
                                BufferedImage bi = imgObj.getImage();
                                if (bi != null) {
                                    count++;
                                    zos.putNextEntry(new ZipEntry("page" + pageNum + "_img" + count + ".png"));
                                    ImageIO.write(bi, "png", zos);
                                    zos.closeEntry();
                                }
                            }
                        }
                    }
                    pageNum++;
                }
            }
            if (count == 0) {
                Files.deleteIfExists(zipPath);
                throw new FileConversionException("No embedded raster images found in this PDF.");
            }
            return buildResult(source, zipName, "zip", zipPath, "Extracted " + count + " embedded image(s) into ZIP.");
        }
    }

    private FileConversionResponse addBlankPages(
            StoredFile source, Integer afterPageObj, Integer countObj, String sessionId) throws IOException {
        int count = countObj == null ? 1 : Math.max(1, Math.min(20, countObj));
        try (PDDocument doc = loadUnencrypted(source)) {
            int total = doc.getNumberOfPages();
            int after = afterPageObj == null ? total : Math.max(0, Math.min(total, afterPageObj));
            PDPage refPage = total > 0 ? doc.getPage(0) : new PDPage(PDRectangle.A4);
            PDRectangle size = refPage.getMediaBox();

            if (after >= total) {
                for (int i = 0; i < count; i++) {
                    doc.addPage(new PDPage(size));
                }
            } else {
                PDPage targetBefore = doc.getPage(after);
                for (int i = 0; i < count; i++) {
                    doc.getPages().insertBefore(new PDPage(size), targetBefore);
                }
            }
            String outName = replaceExtension(source.originalFilename(), "with_blanks.pdf");
            Path outPath = storageService.allocateOutputPath(sessionId, outName);
            doc.save(outPath.toFile());
            return buildResult(source, outName, "pdf", outPath,
                    "Added " + count + " blank page(s) after page " + after + ".");
        }
    }

    private PDDocument loadUnencrypted(StoredFile source) throws IOException {
        try {
            return Loader.loadPDF(source.path().toFile());
        } catch (InvalidPasswordException ex) {
            throw new FileConversionException("PDF is password-protected. Use 'Unlock PDF' with the valid password first.");
        }
    }

    private List<Integer> parsePageList(String rangeSpec, int maxPages, boolean deduplicate) {
        if (rangeSpec == null || rangeSpec.isBlank()) {
            return List.of();
        }
        List<Integer> pages = new ArrayList<>();
        Set<Integer> seen = new LinkedHashSet<>();
        for (String token : rangeSpec.split(",")) {
            String t = token.trim();
            if (t.isEmpty()) continue;
            if (t.contains("-")) {
                String[] parts = t.split("-", 2);
                int start = parsePageNum(parts[0], maxPages);
                int end = parsePageNum(parts[1], maxPages);
                int step = start <= end ? 1 : -1;
                for (int p = start; step > 0 ? p <= end : p >= end; p += step) {
                    if (!deduplicate || seen.add(p)) pages.add(p);
                }
            } else {
                int p = parsePageNum(t, maxPages);
                if (!deduplicate || seen.add(p)) pages.add(p);
            }
        }
        return pages;
    }

    private List<List<Integer>> parseSplitGroups(String rangeSpec, int totalPages) {
        List<List<Integer>> groups = new ArrayList<>();
        if (rangeSpec == null || rangeSpec.isBlank()) {
            for (int p = 1; p <= totalPages; p++) {
                groups.add(List.of(p));
            }
            return groups;
        }
        for (String part : rangeSpec.split(",")) {
            List<Integer> pages = parsePageList(part, totalPages, true);
            if (!pages.isEmpty()) groups.add(pages);
        }
        if (groups.isEmpty()) {
            throw new FileConversionException("Invalid split range specification.");
        }
        return groups;
    }

    private int parsePageNum(String raw, int maxPages) {
        try {
            int val = Integer.parseInt(raw.trim());
            if (val < 1 || val > maxPages) {
                throw new FileConversionException("Page number " + val + " out of bounds (1–" + maxPages + ").");
            }
            return val;
        } catch (NumberFormatException ex) {
            throw new FileConversionException("Invalid page number: '" + raw + "'.");
        }
    }

    private Set<Integer> allPagesSet(int total) {
        Set<Integer> set = new LinkedHashSet<>();
        for (int i = 1; i <= total; i++) set.add(i);
        return set;
    }

    private List<String> wrapLine(String text, PDType1Font font, float fontSize, float maxWidth) throws IOException {
        if (text.isEmpty()) {
            return List.of("");
        }
        List<String> lines = new ArrayList<>();
        StringBuilder current = new StringBuilder();
        for (String word : text.split(" ")) {
            String candidate = current.isEmpty() ? word : current + " " + word;
            float width = font.getStringWidth(candidate) / 1000f * fontSize;
            if (width > maxWidth && !current.isEmpty()) {
                lines.add(current.toString());
                current = new StringBuilder(word);
            } else {
                current = new StringBuilder(candidate);
            }
        }
        if (!current.isEmpty()) {
            lines.add(current.toString());
        }
        return lines;
    }

    private String sanitizePdfText(String text) {
        return text.replaceAll("[^\\x20-\\x7E]", " ");
    }

    private FileConversionResponse buildResult(
            StoredFile source, String outName, String outFormat, Path outPath, String message) {
        StoredFile generated = storageService.registerGeneratedFile(
                source.sessionId(), outName, outFormat, detectionService.getMimeType(outFormat), outPath);
        return buildCustomResult(source.fileId(), generated, source.sizeBytes(), message);
    }

    private FileConversionResponse buildCustomResult(
            String sourceId, StoredFile generated, long originalSize, String message) {
        long convertedSize = generated.sizeBytes();
        long savedBytes = originalSize - convertedSize;
        boolean smaller = convertedSize < originalSize;
        double pct = originalSize > 0
                ? Math.round(((double) Math.abs(savedBytes) / originalSize) * 1000.0) / 10.0
                : 0.0;
        String sizeNote = smaller
                ? String.format(Locale.ROOT, " (saved %.1f%% / %s smaller)", pct, FileDetectionService.formatSize(savedBytes))
                : String.format(Locale.ROOT, " (%s)", FileDetectionService.formatSize(convertedSize));
        String previewUrl = Set.of("png", "jpg", "pdf").contains(generated.format())
                ? "/api/files/preview/" + generated.fileId()
                : "";
        return new FileConversionResponse(
                ConversionStatus.COMPLETED,
                sourceId,
                generated.fileId(),
                generated.originalFilename(),
                "/api/files/download/" + generated.fileId(),
                previewUrl,
                originalSize,
                convertedSize,
                Math.max(savedBytes, 0),
                smaller ? pct : 0.0,
                smaller,
                null,
                null,
                message + sizeNote);
    }

    private String replaceExtension(String originalFilename, String newExt) {
        int idx = originalFilename.lastIndexOf('.');
        String base = idx > 0 ? originalFilename.substring(0, idx) : originalFilename;
        return base + "." + newExt;
    }

    private String escapeHtml(String s) {
        return s.replace("&", "&amp;").replace("<", "&lt;").replace(">", "&gt;");
    }

    private String escapeCsv(String s) {
        if (s.contains(",") || s.contains("\"") || s.contains("\n")) {
            return "\"" + s.replace("\"", "\"\"") + "\"";
        }
        return s;
    }
}
