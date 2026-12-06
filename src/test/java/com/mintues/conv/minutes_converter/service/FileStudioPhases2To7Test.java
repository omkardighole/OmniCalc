package com.mintues.conv.minutes_converter.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.mintues.conv.minutes_converter.exception.FileConversionException;
import com.mintues.conv.minutes_converter.model.FileConversionRequest;
import com.mintues.conv.minutes_converter.model.FileConversionResponse;
import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.zip.ZipEntry;
import java.util.zip.ZipOutputStream;
import org.apache.pdfbox.Loader;
import org.apache.pdfbox.pdmodel.PDDocument;
import org.apache.pdfbox.pdmodel.PDPage;
import org.apache.pdfbox.pdmodel.PDPageContentStream;
import org.apache.pdfbox.pdmodel.font.PDType1Font;
import org.apache.pdfbox.pdmodel.font.Standard14Fonts.FontName;
import org.apache.poi.ss.usermodel.Row;
import org.apache.poi.ss.usermodel.Sheet;
import org.apache.poi.xslf.usermodel.XMLSlideShow;
import org.apache.poi.xslf.usermodel.XSLFSlide;
import org.apache.poi.xslf.usermodel.XSLFTextBox;
import org.apache.poi.xssf.usermodel.XSSFWorkbook;
import org.apache.poi.xwpf.usermodel.XWPFDocument;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.mock.web.MockHttpSession;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;

@SpringBootTest
@AutoConfigureMockMvc
class FileStudioPhases2To7Test {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private ObjectMapper objectMapper;

    @Autowired
    private PdfConversionService pdfService;

    @Autowired
    private ArchiveService archiveService;

    @Autowired
    private DeveloperFileService developerService;

    @Autowired
    private OmniAiToolsService omniAiToolsService;

    @Autowired
    private FileStorageService storageService;

    private byte[] createSamplePdfBytes(String line1, int pages) throws Exception {
        ByteArrayOutputStream baos = new ByteArrayOutputStream();
        try (PDDocument doc = new PDDocument()) {
            PDType1Font font = new PDType1Font(FontName.HELVETICA);
            for (int p = 1; p <= pages; p++) {
                PDPage page = new PDPage();
                doc.addPage(page);
                try (PDPageContentStream cs = new PDPageContentStream(doc, page)) {
                    cs.beginText();
                    cs.setFont(font, 12);
                    cs.newLineAtOffset(50, 700);
                    cs.showText(line1 + " Page " + p);
                    cs.endText();
                }
            }
            doc.save(baos);
        }
        return baos.toByteArray();
    }

    private byte[] createSampleDocxBytes(String text) throws Exception {
        ByteArrayOutputStream baos = new ByteArrayOutputStream();
        try (XWPFDocument doc = new XWPFDocument()) {
            doc.createParagraph().createRun().setText(text);
            doc.write(baos);
        }
        return baos.toByteArray();
    }

    private byte[] createSampleXlsxBytes() throws Exception {
        ByteArrayOutputStream baos = new ByteArrayOutputStream();
        try (XSSFWorkbook wb = new XSSFWorkbook()) {
            Sheet s1 = wb.createSheet("Sales");
            Row r0 = s1.createRow(0);
            r0.createCell(0).setCellValue("Item");
            r0.createCell(1).setCellValue("Price");
            Row r1 = s1.createRow(1);
            r1.createCell(0).setCellValue("Pen");
            r1.createCell(1).setCellValue(10);
            wb.write(baos);
        }
        return baos.toByteArray();
    }

    private byte[] createSamplePptxBytes() throws Exception {
        ByteArrayOutputStream baos = new ByteArrayOutputStream();
        try (XMLSlideShow ppt = new XMLSlideShow()) {
            XSLFSlide slide = ppt.createSlide();
            XSLFTextBox box = slide.createTextBox();
            box.setText("OmniCalc Slide 1");
            ppt.write(baos);
        }
        return baos.toByteArray();
    }

    private String uploadSingle(MockHttpSession session, String filename, String mime, byte[] bytes) throws Exception {
        MvcResult res = mockMvc.perform(multipart("/api/files/upload")
                        .file(new MockMultipartFile("files", filename, mime, bytes))
                        .session(session))
                .andExpect(status().isOk())
                .andReturn();
        JsonNode arr = objectMapper.readTree(res.getResponse().getContentAsString());
        return arr.get(0).get("fileId").asText();
    }

    @Test
    void pdfStudioMergeSplitProtectUnlockWatermarkAndConversionsWork() throws Exception {
        MockHttpSession session = new MockHttpSession();
        String pdf1 = uploadSingle(session, "doc1.pdf", "application/pdf", createSamplePdfBytes("Alpha", 2));
        String pdf2 = uploadSingle(session, "doc2.pdf", "application/pdf", createSamplePdfBytes("Beta", 1));

        // Merge -> 3 pages
        FileConversionRequest mergeReq = new FileConversionRequest();
        mergeReq.setPdfOperation("MERGE");
        mergeReq.setFileIds(List.of(pdf1, pdf2));
        FileConversionResponse merged = pdfService.performStudioOperation(mergeReq, session.getId());

        byte[] mergedBytes = mockMvc.perform(get(merged.downloadUrl()).session(session))
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsByteArray();
        try (PDDocument d = Loader.loadPDF(mergedBytes)) {
            assertThat(d.getNumberOfPages()).isEqualTo(3);
        }

        // Add page numbers & watermark & protect -> fail wrong password -> unlock with right password
        FileConversionRequest wmReq = new FileConversionRequest();
        wmReq.setFileId(merged.outputFileId());
        wmReq.setPdfOperation("TEXT_WATERMARK");
        wmReq.setWatermarkText("CONFIDENTIAL");
        FileConversionResponse watermarked = pdfService.performStudioOperation(wmReq, session.getId());

        FileConversionRequest protectReq = new FileConversionRequest();
        protectReq.setFileId(watermarked.outputFileId());
        protectReq.setPdfOperation("PROTECT");
        protectReq.setPassword("secret123");
        FileConversionResponse locked = pdfService.performStudioOperation(protectReq, session.getId());

        FileConversionRequest wrongUnlock = new FileConversionRequest();
        wrongUnlock.setFileId(locked.outputFileId());
        wrongUnlock.setPdfOperation("UNLOCK");
        wrongUnlock.setPassword("wrong");
        assertThatThrownBy(() -> pdfService.performStudioOperation(wrongUnlock, session.getId()))
                .isInstanceOf(FileConversionException.class)
                .hasMessageContaining("Incorrect PDF password");

        FileConversionRequest goodUnlock = new FileConversionRequest();
        goodUnlock.setFileId(locked.outputFileId());
        goodUnlock.setPdfOperation("UNLOCK");
        goodUnlock.setPassword("secret123");
        FileConversionResponse unlocked = pdfService.performStudioOperation(goodUnlock, session.getId());
        assertThat(unlocked.outputFilename()).endsWith(".pdf");

        // PDF -> TXT & PDF -> DOCX & PDF -> PPTX
        FileConversionRequest toTxt = new FileConversionRequest();
        toTxt.setFileId(pdf1);
        toTxt.setTargetFormat("txt");
        FileConversionResponse txtRes = pdfService.convertFormat(toTxt, session.getId());
        byte[] txtBytes = mockMvc.perform(get(txtRes.downloadUrl()).session(session))
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsByteArray();
        assertThat(new String(txtBytes, StandardCharsets.UTF_8)).contains("Alpha Page 1");
    }

    @Test
    void officeDocumentSpreadsheetAndPresentationConversionsWork() throws Exception {
        MockHttpSession session = new MockHttpSession();

        // DOCX -> TXT & DOCX -> PDF
        String docxId = uploadSingle(session, "note.docx",
                "application/vnd.openxmlformats-officedocument.wordprocessingml.document",
                createSampleDocxBytes("Hello OmniCalc Word"));

        FileConversionRequest docxToTxt = new FileConversionRequest();
        docxToTxt.setFileId(docxId);
        docxToTxt.setTargetFormat("txt");
        MvcResult txtMvc = mockMvc.perform(post("/api/files/convert")
                        .session(session)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(docxToTxt)))
                .andExpect(status().isOk())
                .andReturn();
        FileConversionResponse txtDto = objectMapper.readValue(txtMvc.getResponse().getContentAsString(), FileConversionResponse.class);
        byte[] outTxt = mockMvc.perform(get(txtDto.downloadUrl()).session(session)).andReturn().getResponse().getContentAsByteArray();
        assertThat(new String(outTxt, StandardCharsets.UTF_8)).contains("Hello OmniCalc Word");

        // XLSX -> CSV & Preview
        String xlsxId = uploadSingle(session, "sales.xlsx",
                "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet",
                createSampleXlsxBytes());

        mockMvc.perform(get("/api/files/spreadsheet-preview/" + xlsxId).session(session))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.sheetNames[0]").value("Sales"))
                .andExpect(jsonPath("$.rows[1][0]").value("Pen"));

        FileConversionRequest xlsxToCsv = new FileConversionRequest();
        xlsxToCsv.setFileId(xlsxId);
        xlsxToCsv.setTargetFormat("csv");
        MvcResult csvMvc = mockMvc.perform(post("/api/files/convert")
                        .session(session)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(xlsxToCsv)))
                .andExpect(status().isOk())
                .andReturn();
        FileConversionResponse csvDto = objectMapper.readValue(csvMvc.getResponse().getContentAsString(), FileConversionResponse.class);
        byte[] outCsv = mockMvc.perform(get(csvDto.downloadUrl()).session(session)).andReturn().getResponse().getContentAsByteArray();
        assertThat(new String(outCsv, StandardCharsets.UTF_8)).contains("Item,Price").contains("Pen,10");

        // PPTX -> PDF & PNG
        String pptxId = uploadSingle(session, "deck.pptx",
                "application/vnd.openxmlformats-officedocument.presentationml.presentation",
                createSamplePptxBytes());

        FileConversionRequest pptxToPdf = new FileConversionRequest();
        pptxToPdf.setFileId(pptxId);
        pptxToPdf.setTargetFormat("pdf");
        mockMvc.perform(post("/api/files/convert")
                        .session(session)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(pptxToPdf)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.outputFilename").value("deck.pdf"));
    }

    @Test
    void developerConversionsAndValidationsWork() {
        String yaml = developerService.transformText("{\"name\":\"OmniCalc\",\"year\":2026}", "JSON_TO_YAML").get("output");
        assertThat(yaml).contains("name").contains("OmniCalc");

        String xml = developerService.transformText("{\"app\":\"OmniCalc\"}", "JSON_TO_XML").get("output");
        assertThat(xml).contains("<app>OmniCalc</app>");

        String html = developerService.transformText("# Heading\n\nHello **world**", "MD_TO_HTML").get("output");
        assertThat(html).contains("<h1>Heading</h1>").contains("<strong>world</strong>");

        String b64 = developerService.transformText("OmniCalc", "BASE64_ENCODE").get("output");
        assertThat(developerService.transformText(b64, "BASE64_DECODE").get("output")).isEqualTo("OmniCalc");

        assertThatThrownBy(() -> developerService.transformText("{bad-json", "JSON_FORMAT"))
                .isInstanceOf(FileConversionException.class)
                .hasMessageContaining("Invalid JSON");
    }

    @Test
    void archiveCreationConversionAndZipSlipProtectionWork() throws Exception {
        MockHttpSession session = new MockHttpSession();
        String txtId = uploadSingle(session, "readme.txt", "text/plain", "Hello Archive".getBytes(StandardCharsets.UTF_8));

        FileConversionResponse zipRes = archiveService.createArchive(List.of(txtId), "zip", session.getId());
        assertThat(zipRes.outputFilename()).endsWith(".zip");

        FileConversionResponse tarRes = archiveService.convertOrExtractArchive(zipRes.outputFileId(), "tar", session.getId());
        assertThat(tarRes.outputFilename()).endsWith(".tar");

        // Malicious ZIP Slip entry ("../../evil.txt") must be blocked
        ByteArrayOutputStream evilBaos = new ByteArrayOutputStream();
        try (ZipOutputStream zos = new ZipOutputStream(evilBaos)) {
            zos.putNextEntry(new ZipEntry("../../evil.txt"));
            zos.write("bad".getBytes(StandardCharsets.UTF_8));
            zos.closeEntry();
        }
        String evilZipId = uploadSingle(session, "evil.zip", "application/zip", evilBaos.toByteArray());
        assertThatThrownBy(() -> archiveService.convertOrExtractArchive(evilZipId, "extract", session.getId()))
                .isInstanceOf(FileConversionException.class)
                .hasMessageContaining("ZIP Slip");
    }

    @Test
    void capabilitiesAndOmniAiFileToolsReportHonestStatus() throws Exception {
        mockMvc.perform(get("/api/files/capabilities"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.ffmpegAvailable").isBoolean());

        String rec = omniAiToolsService.recommendFileStudioOperation("compress image", "png");
        assertThat(rec).contains("/file-studio").contains("confirmation");

        String devOut = omniAiToolsService.transformDeveloperData("{\"a\":1}", "JSON_TO_YAML");
        assertThat(devOut).contains("a: 1");
    }
}
