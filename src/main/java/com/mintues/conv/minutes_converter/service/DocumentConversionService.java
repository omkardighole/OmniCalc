package com.mintues.conv.minutes_converter.service;

import com.mintues.conv.minutes_converter.exception.FileConversionException;
import com.mintues.conv.minutes_converter.model.ConversionStatus;
import com.mintues.conv.minutes_converter.model.FileConversionRequest;
import com.mintues.conv.minutes_converter.model.FileConversionResponse;
import com.mintues.conv.minutes_converter.service.FileStorageService.StoredFile;
import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.concurrent.TimeUnit;
import java.util.zip.ZipEntry;
import java.util.zip.ZipFile;
import java.util.zip.ZipOutputStream;
import javax.swing.text.Document;
import javax.swing.text.rtf.RTFEditorKit;
import org.apache.poi.xwpf.usermodel.XWPFDocument;
import org.apache.poi.xwpf.usermodel.XWPFParagraph;
import org.apache.poi.xwpf.usermodel.XWPFRun;
import org.apache.poi.xwpf.usermodel.XWPFTable;
import org.apache.poi.xwpf.usermodel.XWPFTableCell;
import org.apache.poi.xwpf.usermodel.XWPFTableRow;
import org.jsoup.Jsoup;
import org.jsoup.nodes.Element;
import org.jsoup.parser.Parser;
import org.springframework.stereotype.Service;

/**
 * Handles Document conversions across DOCX, TXT, HTML, RTF, ODT, and PDF
 * (using Apache POI, Jsoup, PDFBox, and optional LibreOffice when installed).
 */
@Service
public class DocumentConversionService {

    private final FileStorageService storageService;
    private final FileDetectionService detectionService;
    private final PdfConversionService pdfConversionService;
    private final BinaryAvailabilityService binaryService;

    public DocumentConversionService(
            FileStorageService storageService,
            FileDetectionService detectionService,
            PdfConversionService pdfConversionService,
            BinaryAvailabilityService binaryService) {
        this.storageService = storageService;
        this.detectionService = detectionService;
        this.pdfConversionService = pdfConversionService;
        this.binaryService = binaryService;
    }

    public FileConversionResponse convert(FileConversionRequest request, String sessionId) {
        StoredFile source = storageService.getOwnedFile(request.getFileId(), sessionId);
        String sourceFmt = source.format();
        String target = detectionService.normalizeFormat(request.getTargetFormat());

        try {
            if ("pdf".equals(target) && binaryService.isLibreOfficeAvailable()
                    && List.of("docx", "odt", "rtf").contains(sourceFmt)) {
                return convertViaLibreOffice(source, "pdf", sessionId);
            }

            return switch (sourceFmt + "->" + target) {
                case "docx->txt" -> docxToTxt(source, sessionId);
                case "docx->html" -> docxToHtml(source, sessionId);
                case "docx->pdf" -> pdfConversionService.writeTextToPdf(source, extractDocxText(source.path()), sessionId);
                case "docx->odt" -> textLinesToOdt(source, extractDocxParagraphs(source.path()), sessionId);
                case "odt->docx" -> textLinesToDocx(source, extractOdtParagraphs(source.path()), sessionId);
                case "odt->txt" -> writeTextResult(source, String.join("\n", extractOdtParagraphs(source.path())), "txt", sessionId, "Extracted ODT text.");
                case "rtf->txt" -> writeTextResult(source, extractRtfText(source.path()), "txt", sessionId, "Extracted RTF text.");
                case "rtf->docx" -> textLinesToDocx(source, List.of(extractRtfText(source.path()).split("\\R")), sessionId);
                case "rtf->pdf" -> pdfConversionService.writeTextToPdf(source, extractRtfText(source.path()), sessionId);
                case "txt->docx" -> textLinesToDocx(source, Files.readAllLines(source.path(), StandardCharsets.UTF_8), sessionId);
                case "txt->pdf" -> pdfConversionService.writeTextToPdf(source, Files.readString(source.path(), StandardCharsets.UTF_8), sessionId);
                case "html->docx" -> htmlToDocx(source, sessionId);
                case "html->pdf" -> pdfConversionService.writeTextToPdf(source, Jsoup.parse(Files.readString(source.path(), StandardCharsets.UTF_8)).text(), sessionId);
                default -> throw new FileConversionException("Unsupported document conversion: "
                        + sourceFmt.toUpperCase(Locale.ROOT) + " -> " + target.toUpperCase(Locale.ROOT));
            };
        } catch (IOException ex) {
            throw new FileConversionException("Document conversion failed: " + ex.getMessage(), ex);
        }
    }

    private FileConversionResponse docxToTxt(StoredFile source, String sessionId) throws IOException {
        String text = extractDocxText(source.path());
        return writeTextResult(source, text, "txt", sessionId, "Extracted paragraphs and table text from DOCX.");
    }

    private FileConversionResponse docxToHtml(StoredFile source, String sessionId) throws IOException {
        StringBuilder html = new StringBuilder("<!DOCTYPE html><html><head><meta charset=\"UTF-8\"><title>")
                .append(escapeHtml(source.originalFilename())).append("</title></head><body>\n");
        try (InputStream in = Files.newInputStream(source.path());
             XWPFDocument doc = new XWPFDocument(in)) {
            for (XWPFParagraph p : doc.getParagraphs()) {
                String t = p.getText();
                if (!t.isBlank()) {
                    html.append("  <p>");
                    for (XWPFRun run : p.getRuns()) {
                        String rt = escapeHtml(run.text());
                        if (run.isBold()) rt = "<strong>" + rt + "</strong>";
                        if (run.isItalic()) rt = "<em>" + rt + "</em>";
                        html.append(rt);
                    }
                    html.append("</p>\n");
                }
            }
            for (XWPFTable table : doc.getTables()) {
                html.append("  <table border=\"1\" cellpadding=\"6\" cellspacing=\"0\">\n");
                for (XWPFTableRow row : table.getRows()) {
                    html.append("    <tr>");
                    for (XWPFTableCell cell : row.getTableCells()) {
                        html.append("<td>").append(escapeHtml(cell.getText())).append("</td>");
                    }
                    html.append("</tr>\n");
                }
                html.append("  </table>\n");
            }
        }
        html.append("</body></html>");
        return writeTextResult(source, html.toString(), "html", sessionId, "Converted DOCX paragraphs and tables to HTML.");
    }

    private FileConversionResponse htmlToDocx(StoredFile source, String sessionId) throws IOException {
        String html = Files.readString(source.path(), StandardCharsets.UTF_8);
        org.jsoup.nodes.Document doc = Jsoup.parse(html);
        List<String> lines = new ArrayList<>();
        for (Element el : doc.body().select("h1,h2,h3,h4,p,li")) {
            String t = el.text().trim();
            if (!t.isEmpty()) {
                lines.add(t);
            }
        }
        if (lines.isEmpty()) {
            lines.add(doc.text());
        }
        return textLinesToDocx(source, lines, sessionId);
    }

    private FileConversionResponse textLinesToDocx(StoredFile source, List<String> lines, String sessionId) throws IOException {
        String outName = replaceExtension(source.originalFilename(), "docx");
        Path outPath = storageService.allocateOutputPath(sessionId, outName);
        try (XWPFDocument docx = new XWPFDocument()) {
            for (String line : lines) {
                XWPFParagraph p = docx.createParagraph();
                p.createRun().setText(line);
            }
            try (var out = Files.newOutputStream(outPath)) {
                docx.write(out);
            }
        }
        return registerResult(source, outName, "docx", outPath, "Created DOCX document with " + lines.size() + " paragraph(s).");
    }

    private FileConversionResponse textLinesToOdt(StoredFile source, List<String> lines, String sessionId) throws IOException {
        String outName = replaceExtension(source.originalFilename(), "odt");
        Path outPath = storageService.allocateOutputPath(sessionId, outName);

        StringBuilder contentXml = new StringBuilder();
        contentXml.append("<?xml version=\"1.0\" encoding=\"UTF-8\"?>\n");
        contentXml.append("<office:document-content xmlns:office=\"urn:oasis:names:tc:opendocument:xmlns:office:1.0\" ");
        contentXml.append("xmlns:text=\"urn:oasis:names:tc:opendocument:xmlns:text:1.0\" office:version=\"1.2\">\n");
        contentXml.append("<office:body><office:text>\n");
        for (String line : lines) {
            contentXml.append("<text:p>").append(escapeHtml(line)).append("</text:p>\n");
        }
        contentXml.append("</office:text></office:body></office:document-content>");

        String manifest = "<?xml version=\"1.0\" encoding=\"UTF-8\"?>\n"
                + "<manifest:manifest xmlns:manifest=\"urn:oasis:names:tc:opendocument:xmlns:manifest:1.0\" manifest:version=\"1.2\">\n"
                + "  <manifest:file-entry manifest:full-path=\"/\" manifest:media-type=\"application/vnd.oasis.opendocument.text\"/>\n"
                + "  <manifest:file-entry manifest:full-path=\"content.xml\" manifest:media-type=\"text/xml\"/>\n"
                + "</manifest:manifest>";

        try (ZipOutputStream zos = new ZipOutputStream(Files.newOutputStream(outPath))) {
            zos.putNextEntry(new ZipEntry("mimetype"));
            zos.write("application/vnd.oasis.opendocument.text".getBytes(StandardCharsets.US_ASCII));
            zos.closeEntry();

            zos.putNextEntry(new ZipEntry("META-INF/manifest.xml"));
            zos.write(manifest.getBytes(StandardCharsets.UTF_8));
            zos.closeEntry();

            zos.putNextEntry(new ZipEntry("content.xml"));
            zos.write(contentXml.toString().getBytes(StandardCharsets.UTF_8));
            zos.closeEntry();
        }
        return registerResult(source, outName, "odt", outPath, "Created OpenDocument Text (ODT) archive.");
    }

    private List<String> extractOdtParagraphs(Path odtPath) throws IOException {
        try (ZipFile zip = new ZipFile(odtPath.toFile())) {
            ZipEntry entry = zip.getEntry("content.xml");
            if (entry == null) {
                throw new FileConversionException("Invalid ODT file: missing content.xml.");
            }
            try (InputStream in = zip.getInputStream(entry)) {
                String xml = new String(in.readAllBytes(), StandardCharsets.UTF_8);
                org.jsoup.nodes.Document doc = Jsoup.parse(xml, "", Parser.xmlParser());
                List<String> lines = new ArrayList<>();
                for (Element p : doc.select("text|p, text|h")) {
                    lines.add(p.text());
                }
                return lines;
            }
        }
    }

    private String extractDocxText(Path path) throws IOException {
        return String.join("\n", extractDocxParagraphs(path));
    }

    private List<String> extractDocxParagraphs(Path path) throws IOException {
        List<String> lines = new ArrayList<>();
        try (InputStream in = Files.newInputStream(path);
             XWPFDocument doc = new XWPFDocument(in)) {
            for (XWPFParagraph p : doc.getParagraphs()) {
                lines.add(p.getText());
            }
            for (XWPFTable table : doc.getTables()) {
                for (XWPFTableRow row : table.getRows()) {
                    List<String> cells = new ArrayList<>();
                    for (XWPFTableCell cell : row.getTableCells()) {
                        cells.add(cell.getText());
                    }
                    lines.add(String.join(" | ", cells));
                }
            }
        }
        return lines;
    }

    private String extractRtfText(Path path) {
        try (InputStream in = Files.newInputStream(path)) {
            RTFEditorKit kit = new RTFEditorKit();
            Document doc = kit.createDefaultDocument();
            kit.read(in, doc, 0);
            return doc.getText(0, doc.getLength());
        } catch (Exception ex) {
            throw new FileConversionException("Unable to parse RTF content: " + ex.getMessage(), ex);
        }
    }

    private FileConversionResponse convertViaLibreOffice(
            StoredFile source, String targetExt, String sessionId) throws IOException {
        Path outDir = storageService.allocateOutputPath(sessionId, "lo_out").getParent();
        try {
            Process p = new ProcessBuilder(
                    binaryService.getLibreOfficeBinary(),
                    "--headless", "--convert-to", targetExt,
                    "--outdir", outDir.toString(),
                    source.path().toString())
                    .redirectErrorStream(true)
                    .start();
            boolean finished = p.waitFor(25, TimeUnit.SECONDS);
            if (!finished || p.exitValue() != 0) {
                throw new FileConversionException("LibreOffice conversion failed.");
            }
            String inputBase = source.path().getFileName().toString().replaceFirst("\\.[^.]+$", "");
            Path generated = outDir.resolve(inputBase + "." + targetExt);
            if (!Files.exists(generated)) {
                throw new FileConversionException("LibreOffice did not produce expected output.");
            }
            String cleanName = replaceExtension(source.originalFilename(), targetExt);
            Path finalPath = storageService.allocateOutputPath(sessionId, cleanName);
            Files.move(generated, finalPath);
            return registerResult(source, cleanName, targetExt, finalPath,
                    "Converted with LibreOffice headless for layout fidelity.");
        } catch (InterruptedException ex) {
            Thread.currentThread().interrupt();
            throw new FileConversionException("LibreOffice conversion interrupted.", ex);
        }
    }

    private FileConversionResponse writeTextResult(
            StoredFile source, String content, String ext, String sessionId, String message) throws IOException {
        String outName = replaceExtension(source.originalFilename(), ext);
        Path outPath = storageService.allocateOutputPath(sessionId, outName);
        Files.writeString(outPath, content, StandardCharsets.UTF_8);
        return registerResult(source, outName, ext, outPath, message);
    }

    private FileConversionResponse registerResult(
            StoredFile source, String outName, String outFormat, Path outPath, String message) {
        StoredFile generated = storageService.registerGeneratedFile(
                source.sessionId(), outName, outFormat, detectionService.getMimeType(outFormat), outPath);
        long orig = source.sizeBytes();
        long conv = generated.sizeBytes();
        boolean smaller = conv < orig;
        long saved = Math.max(orig - conv, 0);
        double pct = orig > 0 && smaller ? Math.round(((double) saved / orig) * 1000.0) / 10.0 : 0.0;
        String previewUrl = "pdf".equals(outFormat) ? "/api/files/preview/" + generated.fileId() : "";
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
