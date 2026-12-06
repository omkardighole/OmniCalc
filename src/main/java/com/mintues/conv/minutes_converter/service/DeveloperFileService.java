package com.mintues.conv.minutes_converter.service;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.dataformat.xml.XmlMapper;
import com.fasterxml.jackson.dataformat.yaml.YAMLMapper;
import com.mintues.conv.minutes_converter.exception.FileConversionException;
import com.mintues.conv.minutes_converter.model.ConversionStatus;
import com.mintues.conv.minutes_converter.model.FileConversionRequest;
import com.mintues.conv.minutes_converter.model.FileConversionResponse;
import com.mintues.conv.minutes_converter.service.FileStorageService.StoredFile;
import java.io.IOException;
import java.net.URLDecoder;
import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Base64;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import org.commonmark.node.Node;
import org.commonmark.parser.Parser;
import org.commonmark.renderer.html.HtmlRenderer;
import org.jsoup.Jsoup;
import org.jsoup.nodes.Document;
import org.jsoup.nodes.Element;
import org.springframework.stereotype.Service;

/**
 * Handles Data & Developer text/file conversions: JSON, XML, YAML, CSV, Markdown, HTML, TXT,
 * SQL formatting, JSON formatting/minification, Base64, and URL encode/decode.
 */
@Service
public class DeveloperFileService {

    private final ObjectMapper jsonMapper;
    private final XmlMapper xmlMapper = new XmlMapper();
    private final YAMLMapper yamlMapper = new YAMLMapper();
    private final SpreadsheetConversionService spreadsheetService;
    private final FileStorageService storageService;
    private final FileDetectionService detectionService;

    public DeveloperFileService(
            ObjectMapper jsonMapper,
            SpreadsheetConversionService spreadsheetService,
            FileStorageService storageService,
            FileDetectionService detectionService) {
        this.jsonMapper = jsonMapper;
        this.spreadsheetService = spreadsheetService;
        this.storageService = storageService;
        this.detectionService = detectionService;
    }

    public Map<String, String> transformText(String rawText, String operation) {
        if (rawText == null || rawText.isEmpty()) {
            throw new FileConversionException("Input text cannot be empty.");
        }
        String op = operation == null ? "" : operation.trim().toUpperCase(Locale.ROOT);
        String output = switch (op) {
            case "JSON_TO_XML" -> jsonToXml(rawText);
            case "XML_TO_JSON" -> xmlToJson(rawText);
            case "JSON_TO_YAML" -> jsonToYaml(rawText);
            case "YAML_TO_JSON" -> yamlToJson(rawText);
            case "JSON_TO_CSV" -> jsonToCsv(rawText);
            case "CSV_TO_JSON" -> csvToJson(rawText);
            case "XML_TO_CSV" -> xmlToCsv(rawText);
            case "MD_TO_HTML" -> markdownToHtml(rawText);
            case "HTML_TO_MD" -> htmlToMarkdown(rawText);
            case "TXT_TO_HTML" -> txtToHtml(rawText);
            case "HTML_TO_TXT" -> htmlToTxt(rawText);
            case "JSON_FORMAT" -> formatJson(rawText, true);
            case "JSON_MINIFY" -> formatJson(rawText, false);
            case "SQL_FORMAT" -> formatSql(rawText);
            case "BASE64_ENCODE" -> Base64.getEncoder().encodeToString(rawText.getBytes(StandardCharsets.UTF_8));
            case "BASE64_DECODE" -> decodeBase64(rawText);
            case "URL_ENCODE" -> URLEncoder.encode(rawText, StandardCharsets.UTF_8);
            case "URL_DECODE" -> decodeUrl(rawText);
            default -> throw new FileConversionException("Unsupported developer conversion operation: " + op);
        };
        return Map.of("operation", op, "output", output);
    }

    public FileConversionResponse convertFile(FileConversionRequest request, String sessionId) {
        StoredFile source = storageService.getOwnedFile(request.getFileId(), sessionId);
        String src = source.format();
        String target = detectionService.normalizeFormat(request.getTargetFormat());

        try {
            String content = Files.readString(source.path(), StandardCharsets.UTF_8);
            String op = resolveFileOperation(src, target, request.getDevOperation());
            String resultText = transformText(content, op).get("output");

            String outExt = mapOutputExtension(op, target);
            String outName = replaceExtension(source.originalFilename(), outExt);
            Path outPath = storageService.allocateOutputPath(sessionId, outName);
            Files.writeString(outPath, resultText, StandardCharsets.UTF_8);

            StoredFile generated = storageService.registerGeneratedFile(
                    sessionId, outName, outExt, detectionService.getMimeType(outExt), outPath);
            long orig = source.sizeBytes();
            long conv = generated.sizeBytes();
            boolean smaller = conv < orig;
            long saved = Math.max(orig - conv, 0);
            double pct = orig > 0 && smaller ? Math.round(((double) saved / orig) * 1000.0) / 10.0 : 0.0;

            return new FileConversionResponse(
                    ConversionStatus.COMPLETED, source.fileId(), generated.fileId(), generated.originalFilename(),
                    "/api/files/download/" + generated.fileId(), "",
                    orig, conv, saved, pct, smaller, null, null,
                    "Executed " + op + " successfully.");
        } catch (IOException ex) {
            throw new FileConversionException("Unable to read/write developer file: " + ex.getMessage(), ex);
        }
    }

    private String resolveFileOperation(String src, String target, String explicitOp) {
        if (explicitOp != null && !explicitOp.isBlank()) {
            return explicitOp;
        }
        return switch (src + "->" + target) {
            case "json->xml" -> "JSON_TO_XML";
            case "xml->json" -> "XML_TO_JSON";
            case "json->yaml" -> "JSON_TO_YAML";
            case "yaml->json" -> "YAML_TO_JSON";
            case "json->csv" -> "JSON_TO_CSV";
            case "csv->json" -> "CSV_TO_JSON";
            case "xml->csv" -> "XML_TO_CSV";
            case "md->html" -> "MD_TO_HTML";
            case "html->md" -> "HTML_TO_MD";
            case "txt->html" -> "TXT_TO_HTML";
            case "html->txt" -> "HTML_TO_TXT";
            case "sql->sql" -> "SQL_FORMAT";
            case "json->json" -> "JSON_FORMAT";
            default -> throw new FileConversionException("Unsupported developer file conversion: "
                    + src.toUpperCase(Locale.ROOT) + " -> " + target.toUpperCase(Locale.ROOT));
        };
    }

    private String mapOutputExtension(String op, String target) {
        if ("JSON_FORMAT".equals(op) || "JSON_MINIFY".equals(op)) return "json";
        if ("SQL_FORMAT".equals(op)) return "sql";
        if ("BASE64_ENCODE".equals(op) || "BASE64_DECODE".equals(op)
                || "URL_ENCODE".equals(op) || "URL_DECODE".equals(op)) return "txt";
        return target;
    }

    private String jsonToXml(String json) {
        try {
            JsonNode tree = jsonMapper.readTree(json);
            return xmlMapper.writerWithDefaultPrettyPrinter().withRootName("root").writeValueAsString(tree);
        } catch (Exception ex) {
            throw new FileConversionException("Invalid JSON syntax: " + ex.getMessage(), ex);
        }
    }

    private String xmlToJson(String xml) {
        try {
            JsonNode node = xmlMapper.readTree(xml);
            return jsonMapper.writerWithDefaultPrettyPrinter().writeValueAsString(node);
        } catch (Exception ex) {
            throw new FileConversionException("Invalid XML syntax: " + ex.getMessage(), ex);
        }
    }

    private String jsonToYaml(String json) {
        try {
            JsonNode tree = jsonMapper.readTree(json);
            return yamlMapper.writeValueAsString(tree);
        } catch (Exception ex) {
            throw new FileConversionException("Invalid JSON syntax: " + ex.getMessage(), ex);
        }
    }

    private String yamlToJson(String yaml) {
        try {
            JsonNode tree = yamlMapper.readTree(yaml);
            return jsonMapper.writerWithDefaultPrettyPrinter().writeValueAsString(tree);
        } catch (Exception ex) {
            throw new FileConversionException("Invalid YAML syntax: " + ex.getMessage(), ex);
        }
    }

    private String jsonToCsv(String json) {
        try {
            return spreadsheetService.jsonStringToCsvString(json);
        } catch (IOException ex) {
            throw new FileConversionException("Failed converting JSON to CSV: " + ex.getMessage(), ex);
        }
    }

    private String csvToJson(String csv) {
        String[] lines = csv.replace("\r\n", "\n").split("\n");
        if (lines.length < 1) {
            throw new FileConversionException("CSV input is empty.");
        }
        List<String> headers = splitCsvLine(lines[0]);
        List<Map<String, String>> out = new ArrayList<>();
        for (int i = 1; i < lines.length; i++) {
            if (lines[i].trim().isEmpty()) continue;
            List<String> row = splitCsvLine(lines[i]);
            Map<String, String> obj = new LinkedHashMap<>();
            for (int c = 0; c < headers.size(); c++) {
                obj.put(headers.get(c), c < row.size() ? row.get(c) : "");
            }
            out.add(obj);
        }
        try {
            return jsonMapper.writerWithDefaultPrettyPrinter().writeValueAsString(out);
        } catch (Exception ex) {
            throw new FileConversionException("Unable to serialize CSV to JSON.", ex);
        }
    }

    private String xmlToCsv(String xml) {
        try {
            JsonNode root = xmlMapper.readTree(xml);
            JsonNode arrayNode = root;
            if (root.isObject() && root.size() == 1) {
                arrayNode = root.elements().next();
            }
            if (!arrayNode.isArray()) {
                throw new FileConversionException("XML must contain repeated child elements (rows) to convert to CSV.");
            }
            Set<String> headers = new LinkedHashSet<>();
            for (JsonNode item : arrayNode) {
                if (item.isObject()) item.fieldNames().forEachRemaining(headers::add);
            }
            List<String> cols = new ArrayList<>(headers);
            StringBuilder sb = new StringBuilder(String.join(",", cols)).append('\n');
            for (JsonNode item : arrayNode) {
                for (int i = 0; i < cols.size(); i++) {
                    if (i > 0) sb.append(',');
                    JsonNode val = item.get(cols.get(i));
                    String cell = val == null || val.isNull() ? "" : val.asText();
                    if (cell.contains(",") || cell.contains("\"")) {
                        cell = "\"" + cell.replace("\"", "\"\"") + "\"";
                    }
                    sb.append(cell);
                }
                sb.append('\n');
            }
            return sb.toString();
        } catch (FileConversionException ex) {
            throw ex;
        } catch (Exception ex) {
            throw new FileConversionException("Invalid XML for CSV conversion: " + ex.getMessage(), ex);
        }
    }

    private String markdownToHtml(String md) {
        Parser parser = Parser.builder().build();
        Node document = parser.parse(md);
        return HtmlRenderer.builder().build().render(document);
    }

    private String htmlToMarkdown(String html) {
        Document doc = Jsoup.parse(html);
        StringBuilder md = new StringBuilder();
        for (Element el : doc.body().children()) {
            String tag = el.tagName().toLowerCase(Locale.ROOT);
            switch (tag) {
                case "h1" -> md.append("# ").append(el.text()).append("\n\n");
                case "h2" -> md.append("## ").append(el.text()).append("\n\n");
                case "h3" -> md.append("### ").append(el.text()).append("\n\n");
                case "ul", "ol" -> {
                    for (Element li : el.select("li")) {
                        md.append("- ").append(li.text()).append("\n");
                    }
                    md.append("\n");
                }
                case "pre", "code" -> md.append("```\n").append(el.text()).append("\n```\n\n");
                default -> {
                    if (!el.text().isBlank()) {
                        md.append(el.text()).append("\n\n");
                    }
                }
            }
        }
        return md.toString().trim();
    }

    private String txtToHtml(String txt) {
        StringBuilder sb = new StringBuilder("<!DOCTYPE html><html><head><meta charset=\"UTF-8\"></head><body>\n");
        for (String line : txt.replace("\r\n", "\n").split("\n")) {
            sb.append("  <p>").append(line.replace("&", "&amp;").replace("<", "&lt;").replace(">", "&gt;")).append("</p>\n");
        }
        return sb.append("</body></html>").toString();
    }

    private String htmlToTxt(String html) {
        return Jsoup.parse(html).text();
    }

    private String formatJson(String json, boolean pretty) {
        try {
            JsonNode tree = jsonMapper.readTree(json);
            return pretty
                    ? jsonMapper.writerWithDefaultPrettyPrinter().writeValueAsString(tree)
                    : jsonMapper.writeValueAsString(tree);
        } catch (Exception ex) {
            throw new FileConversionException("Invalid JSON syntax: " + ex.getMessage(), ex);
        }
    }

    private String formatSql(String sql) {
        String compact = sql.trim().replaceAll("\\s+", " ");
        String[] keywords = {
                "SELECT", "FROM", "WHERE", "INNER JOIN", "LEFT JOIN", "RIGHT JOIN",
                "JOIN", "ON", "GROUP BY", "HAVING", "ORDER BY", "LIMIT",
                "INSERT INTO", "VALUES", "UPDATE", "SET", "DELETE FROM", "AND", "OR"
        };
        String formatted = compact;
        for (String kw : keywords) {
            formatted = formatted.replaceAll("(?i)\\b" + kw + "\\b", "\n" + kw);
        }
        return formatted.trim();
    }

    private String decodeBase64(String raw) {
        try {
            return new String(Base64.getDecoder().decode(raw.trim()), StandardCharsets.UTF_8);
        } catch (IllegalArgumentException ex) {
            throw new FileConversionException("Invalid Base64 input string.");
        }
    }

    private String decodeUrl(String raw) {
        try {
            return URLDecoder.decode(raw, StandardCharsets.UTF_8);
        } catch (IllegalArgumentException ex) {
            throw new FileConversionException("Invalid URL-encoded string.");
        }
    }

    private List<String> splitCsvLine(String line) {
        List<String> cells = new ArrayList<>();
        StringBuilder cur = new StringBuilder();
        boolean inQuotes = false;
        for (int i = 0; i < line.length(); i++) {
            char ch = line.charAt(i);
            if (ch == '"') {
                inQuotes = !inQuotes;
            } else if (ch == ',' && !inQuotes) {
                cells.add(cur.toString().trim());
                cur.setLength(0);
            } else {
                cur.append(ch);
            }
        }
        cells.add(cur.toString().trim());
        return cells;
    }

    private String replaceExtension(String originalFilename, String newExt) {
        int idx = originalFilename.lastIndexOf('.');
        String base = idx > 0 ? originalFilename.substring(0, idx) : originalFilename;
        return base + "." + newExt;
    }
}
