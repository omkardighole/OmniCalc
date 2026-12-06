package com.mintues.conv.minutes_converter.service;

import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.mintues.conv.minutes_converter.exception.FileConversionException;
import com.mintues.conv.minutes_converter.model.ConversionStatus;
import com.mintues.conv.minutes_converter.model.FileConversionRequest;
import com.mintues.conv.minutes_converter.model.FileConversionResponse;
import com.mintues.conv.minutes_converter.service.FileStorageService.StoredFile;
import java.io.BufferedReader;
import java.io.BufferedWriter;
import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.zip.ZipEntry;
import java.util.zip.ZipFile;
import java.util.zip.ZipOutputStream;
import org.apache.poi.hssf.usermodel.HSSFWorkbook;
import org.apache.poi.ss.usermodel.Cell;
import org.apache.poi.ss.usermodel.CellType;
import org.apache.poi.ss.usermodel.DataFormatter;
import org.apache.poi.ss.usermodel.Row;
import org.apache.poi.ss.usermodel.Sheet;
import org.apache.poi.ss.usermodel.Workbook;
import org.apache.poi.ss.usermodel.WorkbookFactory;
import org.apache.poi.xssf.usermodel.XSSFWorkbook;
import org.jsoup.Jsoup;
import org.jsoup.nodes.Element;
import org.jsoup.parser.Parser;
import org.springframework.stereotype.Service;

/**
 * Handles Spreadsheet conversions across XLS, XLSX, CSV, TSV, JSON, HTML, ODS, and PDF
 * with single-sheet selection, streaming large CSV support, and preview rows.
 */
@Service
public class SpreadsheetConversionService {

    private final FileStorageService storageService;
    private final FileDetectionService detectionService;
    private final PdfConversionService pdfConversionService;
    private final ObjectMapper objectMapper;

    public SpreadsheetConversionService(
            FileStorageService storageService,
            FileDetectionService detectionService,
            PdfConversionService pdfConversionService,
            ObjectMapper objectMapper) {
        this.storageService = storageService;
        this.detectionService = detectionService;
        this.pdfConversionService = pdfConversionService;
        this.objectMapper = objectMapper;
    }

    public Map<String, Object> previewSheet(String fileId, Integer sheetIndex, String sessionId) {
        StoredFile source = storageService.getOwnedFile(fileId, sessionId);
        int idx = sheetIndex == null ? 0 : Math.max(0, sheetIndex);
        try {
            if ("csv".equals(source.format()) || "tsv".equals(source.format())) {
                char delim = "tsv".equals(source.format()) ? '\t' : ',';
                List<List<String>> rows = new ArrayList<>();
                try (BufferedReader br = Files.newBufferedReader(source.path(), StandardCharsets.UTF_8)) {
                    String line;
                    while ((line = br.readLine()) != null && rows.size() < 25) {
                        rows.add(parseDelimitedLine(line, delim));
                    }
                }
                return Map.of("sheetNames", List.of("Sheet 1"), "rows", rows);
            }

            try (InputStream in = Files.newInputStream(source.path());
                 Workbook wb = WorkbookFactory.create(in)) {
                List<String> names = new ArrayList<>();
                for (int i = 0; i < wb.getNumberOfSheets(); i++) {
                    names.add(wb.getSheetName(i));
                }
                int safeIdx = Math.min(idx, Math.max(0, wb.getNumberOfSheets() - 1));
                List<List<String>> rows = wb.getNumberOfSheets() > 0
                        ? extractSheetRows(wb.getSheetAt(safeIdx), 25)
                        : List.of();
                return Map.of("sheetNames", names, "rows", rows);
            }
        } catch (Exception ex) {
            throw new FileConversionException("Unable to preview spreadsheet: " + ex.getMessage(), ex);
        }
    }

    public FileConversionResponse convert(FileConversionRequest request, String sessionId) {
        StoredFile source = storageService.getOwnedFile(request.getFileId(), sessionId);
        String src = source.format();
        String target = detectionService.normalizeFormat(request.getTargetFormat());

        try {
            if (("xls".equals(src) && "xlsx".equals(target)) || ("xlsx".equals(src) && "xls".equals(target))) {
                return convertExcelFormat(source, target, sessionId);
            }
            if (("xlsx".equals(src) || "xls".equals(src)) && "csv".equals(target)) {
                return excelToCsv(source, request, sessionId);
            }
            if (("xlsx".equals(src) || "xls".equals(src)) && "html".equals(target)) {
                return excelToHtml(source, request.getSheetIndex(), sessionId);
            }
            if (("xlsx".equals(src) || "xls".equals(src)) && "pdf".equals(target)) {
                return excelToPdf(source, request.getSheetIndex(), sessionId);
            }
            if (("xlsx".equals(src) || "xls".equals(src)) && "json".equals(target)) {
                return excelToJson(source, request.getSheetIndex(), sessionId);
            }
            if (("xlsx".equals(src) || "xls".equals(src)) && "ods".equals(target)) {
                return excelToOds(source, sessionId);
            }
            if ("ods".equals(src) && "xlsx".equals(target)) {
                return odsToXlsx(source, sessionId);
            }
            if ("csv".equals(src) && ("xlsx".equals(target) || "xls".equals(target))) {
                return csvToExcel(source, target, sessionId);
            }
            if ("csv".equals(src) && "tsv".equals(target)) {
                return convertDelimiter(source, ',', '\t', "tsv", sessionId);
            }
            if ("tsv".equals(src) && "csv".equals(target)) {
                return convertDelimiter(source, '\t', ',', "csv", sessionId);
            }
            if ("csv".equals(src) && "json".equals(target)) {
                return csvToJson(source, sessionId);
            }
            if ("json".equals(src) && "csv".equals(target)) {
                return jsonToCsv(source, sessionId);
            }
            throw new FileConversionException("Unsupported spreadsheet conversion: "
                    + src.toUpperCase(Locale.ROOT) + " -> " + target.toUpperCase(Locale.ROOT));
        } catch (IOException ex) {
            throw new FileConversionException("Spreadsheet conversion failed: " + ex.getMessage(), ex);
        }
    }

    private FileConversionResponse convertExcelFormat(StoredFile source, String targetExt, String sessionId) throws IOException {
        try (InputStream in = Files.newInputStream(source.path());
             Workbook srcWb = WorkbookFactory.create(in);
             Workbook dstWb = "xlsx".equals(targetExt) ? new XSSFWorkbook() : new HSSFWorkbook()) {
            DataFormatter formatter = new DataFormatter();
            for (int s = 0; s < srcWb.getNumberOfSheets(); s++) {
                Sheet srcSheet = srcWb.getSheetAt(s);
                Sheet dstSheet = dstWb.createSheet(srcSheet.getSheetName());
                for (int r = 0; r <= srcSheet.getLastRowNum(); r++) {
                    Row srcRow = srcSheet.getRow(r);
                    if (srcRow == null) continue;
                    Row dstRow = dstSheet.createRow(r);
                    for (int c = 0; c < srcRow.getLastCellNum(); c++) {
                        Cell srcCell = srcRow.getCell(c);
                        if (srcCell == null) continue;
                        Cell dstCell = dstRow.createCell(c);
                        if (srcCell.getCellType() == CellType.NUMERIC) {
                            dstCell.setCellValue(srcCell.getNumericCellValue());
                        } else if (srcCell.getCellType() == CellType.BOOLEAN) {
                            dstCell.setCellValue(srcCell.getBooleanCellValue());
                        } else {
                            dstCell.setCellValue(formatter.formatCellValue(srcCell));
                        }
                    }
                }
            }
            String outName = replaceExtension(source.originalFilename(), targetExt);
            Path outPath = storageService.allocateOutputPath(sessionId, outName);
            try (var out = Files.newOutputStream(outPath)) {
                dstWb.write(out);
            }
            return buildResult(source, outName, targetExt, outPath,
                    "Converted workbook (" + srcWb.getNumberOfSheets() + " sheet(s)) to " + targetExt.toUpperCase(Locale.ROOT) + ".");
        }
    }

    private FileConversionResponse excelToCsv(StoredFile source, FileConversionRequest req, String sessionId) throws IOException {
        try (InputStream in = Files.newInputStream(source.path());
             Workbook wb = WorkbookFactory.create(in)) {
            int count = wb.getNumberOfSheets();
            if (req.isAllSheets() && count > 1) {
                String zipName = replaceExtension(source.originalFilename(), "sheets_csv.zip");
                Path zipPath = storageService.allocateOutputPath(sessionId, zipName);
                try (ZipOutputStream zos = new ZipOutputStream(Files.newOutputStream(zipPath))) {
                    for (int i = 0; i < count; i++) {
                        Sheet sheet = wb.getSheetAt(i);
                        String safeSheet = sheet.getSheetName().replaceAll("[^a-zA-Z0-9._-]", "_");
                        zos.putNextEntry(new ZipEntry((i + 1) + "_" + safeSheet + ".csv"));
                        zos.write(sheetToCsvString(sheet).getBytes(StandardCharsets.UTF_8));
                        zos.closeEntry();
                    }
                }
                return buildResult(source, zipName, "zip", zipPath, "Exported all " + count + " worksheets as CSV inside ZIP.");
            }

            int idx = req.getSheetIndex() == null ? 0 : Math.max(0, Math.min(count - 1, req.getSheetIndex()));
            String csv = sheetToCsvString(wb.getSheetAt(idx));
            String outName = replaceExtension(source.originalFilename(), "csv");
            Path outPath = storageService.allocateOutputPath(sessionId, outName);
            Files.writeString(outPath, csv, StandardCharsets.UTF_8);
            return buildResult(source, outName, "csv", outPath,
                    "Exported worksheet '" + wb.getSheetAt(idx).getSheetName() + "' to CSV.");
        }
    }

    private FileConversionResponse excelToHtml(StoredFile source, Integer sheetIndex, String sessionId) throws IOException {
        try (InputStream in = Files.newInputStream(source.path());
             Workbook wb = WorkbookFactory.create(in)) {
            int idx = sheetIndex == null ? 0 : Math.max(0, Math.min(wb.getNumberOfSheets() - 1, sheetIndex));
            Sheet sheet = wb.getSheetAt(idx);
            List<List<String>> rows = extractSheetRows(sheet, 5000);
            StringBuilder html = new StringBuilder("<!DOCTYPE html><html><head><meta charset=\"UTF-8\"><title>")
                    .append(escapeHtml(sheet.getSheetName())).append("</title></head><body>\n")
                    .append("<h2>").append(escapeHtml(sheet.getSheetName())).append("</h2>\n")
                    .append("<table border=\"1\" cellpadding=\"6\" cellspacing=\"0\">\n");
            for (List<String> row : rows) {
                html.append("  <tr>");
                for (String cell : row) {
                    html.append("<td>").append(escapeHtml(cell)).append("</td>");
                }
                html.append("</tr>\n");
            }
            html.append("</table></body></html>");
            String outName = replaceExtension(source.originalFilename(), "html");
            Path outPath = storageService.allocateOutputPath(sessionId, outName);
            Files.writeString(outPath, html.toString(), StandardCharsets.UTF_8);
            return buildResult(source, outName, "html", outPath, "Exported worksheet to HTML table.");
        }
    }

    private FileConversionResponse excelToPdf(StoredFile source, Integer sheetIndex, String sessionId) throws IOException {
        try (InputStream in = Files.newInputStream(source.path());
             Workbook wb = WorkbookFactory.create(in)) {
            int idx = sheetIndex == null ? 0 : Math.max(0, Math.min(wb.getNumberOfSheets() - 1, sheetIndex));
            Sheet sheet = wb.getSheetAt(idx);
            StringBuilder text = new StringBuilder("Worksheet: ").append(sheet.getSheetName()).append("\n\n");
            for (List<String> row : extractSheetRows(sheet, 5000)) {
                text.append(String.join(" | ", row)).append('\n');
            }
            return pdfConversionService.writeTextToPdf(source, text.toString(), sessionId);
        }
    }

    private FileConversionResponse excelToJson(StoredFile source, Integer sheetIndex, String sessionId) throws IOException {
        try (InputStream in = Files.newInputStream(source.path());
             Workbook wb = WorkbookFactory.create(in)) {
            int idx = sheetIndex == null ? 0 : Math.max(0, Math.min(wb.getNumberOfSheets() - 1, sheetIndex));
            List<List<String>> rows = extractSheetRows(wb.getSheetAt(idx), 10000);
            List<Map<String, String>> objects = rowsToJsonObjects(rows);
            String json = objectMapper.writerWithDefaultPrettyPrinter().writeValueAsString(objects);
            String outName = replaceExtension(source.originalFilename(), "json");
            Path outPath = storageService.allocateOutputPath(sessionId, outName);
            Files.writeString(outPath, json, StandardCharsets.UTF_8);
            return buildResult(source, outName, "json", outPath, "Converted worksheet rows to JSON.");
        }
    }

    private FileConversionResponse csvToExcel(StoredFile source, String targetExt, String sessionId) throws IOException {
        String outName = replaceExtension(source.originalFilename(), targetExt);
        Path outPath = storageService.allocateOutputPath(sessionId, outName);
        try (Workbook wb = "xlsx".equals(targetExt) ? new XSSFWorkbook() : new HSSFWorkbook();
             BufferedReader br = Files.newBufferedReader(source.path(), StandardCharsets.UTF_8)) {
            Sheet sheet = wb.createSheet("Data");
            String line;
            int r = 0;
            while ((line = br.readLine()) != null) {
                Row row = sheet.createRow(r++);
                List<String> cells = parseDelimitedLine(line, ',');
                for (int c = 0; c < cells.size(); c++) {
                    row.createCell(c).setCellValue(cells.get(c));
                }
            }
            try (var out = Files.newOutputStream(outPath)) {
                wb.write(out);
            }
            return buildResult(source, outName, targetExt, outPath, "Converted " + r + " CSV rows to " + targetExt.toUpperCase(Locale.ROOT) + ".");
        }
    }

    private FileConversionResponse convertDelimiter(
            StoredFile source, char fromDelim, char toDelim, String targetExt, String sessionId) throws IOException {
        String outName = replaceExtension(source.originalFilename(), targetExt);
        Path outPath = storageService.allocateOutputPath(sessionId, outName);
        long count = 0;
        try (BufferedReader br = Files.newBufferedReader(source.path(), StandardCharsets.UTF_8);
             BufferedWriter bw = Files.newBufferedWriter(outPath, StandardCharsets.UTF_8)) {
            String line;
            while ((line = br.readLine()) != null) {
                List<String> cells = parseDelimitedLine(line, fromDelim);
                for (int i = 0; i < cells.size(); i++) {
                    if (i > 0) bw.write(toDelim);
                    bw.write(toDelim == ',' ? escapeCsv(cells.get(i)) : cells.get(i).replace('\t', ' '));
                }
                bw.newLine();
                count++;
            }
        }
        return buildResult(source, outName, targetExt, outPath, "Converted " + count + " rows via streaming.");
    }

    private FileConversionResponse csvToJson(StoredFile source, String sessionId) throws IOException {
        List<List<String>> rows = new ArrayList<>();
        try (BufferedReader br = Files.newBufferedReader(source.path(), StandardCharsets.UTF_8)) {
            String line;
            while ((line = br.readLine()) != null) {
                rows.add(parseDelimitedLine(line, ','));
            }
        }
        String json = objectMapper.writerWithDefaultPrettyPrinter().writeValueAsString(rowsToJsonObjects(rows));
        String outName = replaceExtension(source.originalFilename(), "json");
        Path outPath = storageService.allocateOutputPath(sessionId, outName);
        Files.writeString(outPath, json, StandardCharsets.UTF_8);
        return buildResult(source, outName, "json", outPath, "Converted CSV to JSON array.");
    }

    private FileConversionResponse jsonToCsv(StoredFile source, String sessionId) throws IOException {
        String json = Files.readString(source.path(), StandardCharsets.UTF_8);
        String csv = jsonStringToCsvString(json);
        String outName = replaceExtension(source.originalFilename(), "csv");
        Path outPath = storageService.allocateOutputPath(sessionId, outName);
        Files.writeString(outPath, csv, StandardCharsets.UTF_8);
        return buildResult(source, outName, "csv", outPath, "Converted JSON array to CSV.");
    }

    public String jsonStringToCsvString(String json) throws IOException {
        List<Map<String, Object>> records;
        try {
            records = objectMapper.readValue(json, new TypeReference<>() {});
        } catch (Exception ex) {
            throw new FileConversionException("JSON must be an array of objects (e.g. [{\"name\":\"A\",\"age\":30}]) to convert to CSV.");
        }
        if (records.isEmpty()) {
            return "";
        }
        Set<String> headers = new LinkedHashSet<>();
        for (Map<String, Object> rec : records) {
            headers.addAll(rec.keySet());
        }
        StringBuilder sb = new StringBuilder();
        List<String> headerList = new ArrayList<>(headers);
        for (int i = 0; i < headerList.size(); i++) {
            if (i > 0) sb.append(',');
            sb.append(escapeCsv(headerList.get(i)));
        }
        sb.append('\n');
        for (Map<String, Object> rec : records) {
            for (int i = 0; i < headerList.size(); i++) {
                if (i > 0) sb.append(',');
                Object val = rec.get(headerList.get(i));
                sb.append(escapeCsv(val == null ? "" : String.valueOf(val)));
            }
            sb.append('\n');
        }
        return sb.toString();
    }

    private FileConversionResponse excelToOds(StoredFile source, String sessionId) throws IOException {
        try (InputStream in = Files.newInputStream(source.path());
             Workbook wb = WorkbookFactory.create(in)) {
            StringBuilder xml = new StringBuilder("<?xml version=\"1.0\" encoding=\"UTF-8\"?>\n")
                    .append("<office:document-content xmlns:office=\"urn:oasis:names:tc:opendocument:xmlns:office:1.0\" ")
                    .append("xmlns:table=\"urn:oasis:names:tc:opendocument:xmlns:table:1.0\" ")
                    .append("xmlns:text=\"urn:oasis:names:tc:opendocument:xmlns:text:1.0\" office:version=\"1.2\">\n")
                    .append("<office:body><office:spreadsheet>\n");
            for (int s = 0; s < wb.getNumberOfSheets(); s++) {
                Sheet sheet = wb.getSheetAt(s);
                xml.append("<table:table table:name=\"").append(escapeHtml(sheet.getSheetName())).append("\">\n");
                for (List<String> row : extractSheetRows(sheet, 5000)) {
                    xml.append("  <table:table-row>");
                    for (String cell : row) {
                        xml.append("<table:table-cell office:value-type=\"string\"><text:p>")
                                .append(escapeHtml(cell))
                                .append("</text:p></table:table-cell>");
                    }
                    xml.append("</table:table-row>\n");
                }
                xml.append("</table:table>\n");
            }
            xml.append("</office:spreadsheet></office:body></office:document-content>");

            String outName = replaceExtension(source.originalFilename(), "ods");
            Path outPath = storageService.allocateOutputPath(sessionId, outName);
            String manifest = "<?xml version=\"1.0\" encoding=\"UTF-8\"?>\n"
                    + "<manifest:manifest xmlns:manifest=\"urn:oasis:names:tc:opendocument:xmlns:manifest:1.0\" manifest:version=\"1.2\">\n"
                    + "  <manifest:file-entry manifest:full-path=\"/\" manifest:media-type=\"application/vnd.oasis.opendocument.spreadsheet\"/>\n"
                    + "  <manifest:file-entry manifest:full-path=\"content.xml\" manifest:media-type=\"text/xml\"/>\n"
                    + "</manifest:manifest>";
            try (ZipOutputStream zos = new ZipOutputStream(Files.newOutputStream(outPath))) {
                zos.putNextEntry(new ZipEntry("mimetype"));
                zos.write("application/vnd.oasis.opendocument.spreadsheet".getBytes(StandardCharsets.US_ASCII));
                zos.closeEntry();
                zos.putNextEntry(new ZipEntry("META-INF/manifest.xml"));
                zos.write(manifest.getBytes(StandardCharsets.UTF_8));
                zos.closeEntry();
                zos.putNextEntry(new ZipEntry("content.xml"));
                zos.write(xml.toString().getBytes(StandardCharsets.UTF_8));
                zos.closeEntry();
            }
            return buildResult(source, outName, "ods", outPath, "Converted spreadsheet to OpenDocument (ODS).");
        }
    }

    private FileConversionResponse odsToXlsx(StoredFile source, String sessionId) throws IOException {
        try (ZipFile zip = new ZipFile(source.path().toFile());
             XSSFWorkbook wb = new XSSFWorkbook()) {
            ZipEntry entry = zip.getEntry("content.xml");
            if (entry == null) {
                throw new FileConversionException("Invalid ODS file: missing content.xml.");
            }
            String xml = new String(zip.getInputStream(entry).readAllBytes(), StandardCharsets.UTF_8);
            org.jsoup.nodes.Document doc = Jsoup.parse(xml, "", Parser.xmlParser());
            int sheetNum = 1;
            for (Element table : doc.select("table|table")) {
                String name = table.attr("table:name");
                if (name.isBlank()) name = "Sheet" + sheetNum;
                sheetNum++;
                Sheet sheet = wb.createSheet(name);
                int r = 0;
                for (Element tr : table.select("table|table-row")) {
                    Row row = sheet.createRow(r++);
                    int c = 0;
                    for (Element tc : tr.select("table|table-cell")) {
                        row.createCell(c++).setCellValue(tc.text());
                    }
                }
            }
            String outName = replaceExtension(source.originalFilename(), "xlsx");
            Path outPath = storageService.allocateOutputPath(sessionId, outName);
            try (var out = Files.newOutputStream(outPath)) {
                wb.write(out);
            }
            return buildResult(source, outName, "xlsx", outPath, "Converted ODS spreadsheet to Excel XLSX.");
        }
    }

    private List<Map<String, String>> rowsToJsonObjects(List<List<String>> rows) {
        if (rows.isEmpty()) {
            return List.of();
        }
        List<String> headers = rows.get(0);
        List<Map<String, String>> result = new ArrayList<>();
        for (int r = 1; r < rows.size(); r++) {
            List<String> row = rows.get(r);
            Map<String, String> obj = new LinkedHashMap<>();
            for (int c = 0; c < headers.size(); c++) {
                String key = headers.get(c).isBlank() ? "col_" + (c + 1) : headers.get(c);
                obj.put(key, c < row.size() ? row.get(c) : "");
            }
            result.add(obj);
        }
        return result;
    }

    private List<List<String>> extractSheetRows(Sheet sheet, int limit) {
        DataFormatter formatter = new DataFormatter();
        List<List<String>> rows = new ArrayList<>();
        int max = Math.min(sheet.getLastRowNum() + 1, limit);
        for (int r = 0; r < max; r++) {
            Row row = sheet.getRow(r);
            if (row == null) continue;
            List<String> cells = new ArrayList<>();
            for (int c = 0; c < row.getLastCellNum(); c++) {
                cells.add(formatter.formatCellValue(row.getCell(c)));
            }
            rows.add(cells);
        }
        return rows;
    }

    private String sheetToCsvString(Sheet sheet) {
        StringBuilder sb = new StringBuilder();
        for (List<String> row : extractSheetRows(sheet, 100_000)) {
            for (int i = 0; i < row.size(); i++) {
                if (i > 0) sb.append(',');
                sb.append(escapeCsv(row.get(i)));
            }
            sb.append('\n');
        }
        return sb.toString();
    }

    private List<String> parseDelimitedLine(String line, char delim) {
        List<String> cells = new ArrayList<>();
        StringBuilder cur = new StringBuilder();
        boolean inQuotes = false;
        for (int i = 0; i < line.length(); i++) {
            char ch = line.charAt(i);
            if (ch == '"') {
                if (inQuotes && i + 1 < line.length() && line.charAt(i + 1) == '"') {
                    cur.append('"');
                    i++;
                } else {
                    inQuotes = !inQuotes;
                }
            } else if (ch == delim && !inQuotes) {
                cells.add(cur.toString());
                cur.setLength(0);
            } else {
                cur.append(ch);
            }
        }
        cells.add(cur.toString());
        return cells;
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

    private String escapeCsv(String s) {
        if (s.contains(",") || s.contains("\"") || s.contains("\n") || s.contains("\r")) {
            return "\"" + s.replace("\"", "\"\"") + "\"";
        }
        return s;
    }

    private String escapeHtml(String s) {
        return s.replace("&", "&amp;").replace("<", "&lt;").replace(">", "&gt;");
    }
}
