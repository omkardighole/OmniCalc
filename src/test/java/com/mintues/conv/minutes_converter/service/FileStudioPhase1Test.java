package com.mintues.conv.minutes_converter.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.hamcrest.Matchers.containsString;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.mintues.conv.minutes_converter.exception.FileConversionException;
import com.mintues.conv.minutes_converter.model.FileConversionRequest;
import com.mintues.conv.minutes_converter.model.FileConversionResponse;
import java.awt.Color;
import java.awt.Graphics2D;
import java.awt.image.BufferedImage;
import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import javax.imageio.ImageIO;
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
class FileStudioPhase1Test {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private ObjectMapper objectMapper;

    @Autowired
    private FileStorageService storageService;

    @Autowired
    private ImageConversionService imageConversionService;

    private byte[] createSampleImageBytes(String format, int width, int height) throws Exception {
        BufferedImage img = new BufferedImage(width, height,
                "jpg".equalsIgnoreCase(format) ? BufferedImage.TYPE_INT_RGB : BufferedImage.TYPE_INT_ARGB);
        Graphics2D g = img.createGraphics();
        g.setColor(new Color(56, 189, 248));
        g.fillRect(0, 0, width, height);
        g.setColor(Color.WHITE);
        g.fillRect(10, 10, Math.max(1, width - 20), Math.max(1, height - 20));
        g.dispose();

        ByteArrayOutputStream baos = new ByteArrayOutputStream();
        boolean ok = ImageIO.write(img, format, baos);
        assertThat(ok).isTrue();
        return baos.toByteArray();
    }

    @Test
    void fileStudioPageRenders() throws Exception {
        mockMvc.perform(get("/file-studio"))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("OmniCalc – File Studio")))
                .andExpect(content().string(containsString("Image Converter")));
    }

    @Test
    void uploadConvertToPngJpgAndWebpAndDownloadWorkEndToEnd() throws Exception {
        MockHttpSession sessionA = new MockHttpSession();
        byte[] pngBytes = createSampleImageBytes("png", 120, 80);
        MockMultipartFile upload = new MockMultipartFile("files", "sample.png", "image/png", pngBytes);

        MvcResult uploadResult = mockMvc.perform(multipart("/api/files/upload")
                        .file(upload)
                        .session(sessionA))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].detectedFormat").value("PNG"))
                .andExpect(jsonPath("$[0].width").value(120))
                .andExpect(jsonPath("$[0].height").value(80))
                .andReturn();

        JsonNode arr = objectMapper.readTree(uploadResult.getResponse().getContentAsString());
        String sourceId = arr.get(0).get("fileId").asText();

        // Convert PNG -> WEBP with 90-degree rotation (dimensions become 80x120)
        FileConversionRequest toWebp = new FileConversionRequest();
        toWebp.setFileId(sourceId);
        toWebp.setTargetFormat("webp");
        toWebp.setQuality(80);
        toWebp.setRotateDegrees(90);

        MvcResult webpRes = mockMvc.perform(post("/api/files/convert")
                        .session(sessionA)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(toWebp)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("COMPLETED"))
                .andExpect(jsonPath("$.outputWidth").value(80))
                .andExpect(jsonPath("$.outputHeight").value(120))
                .andReturn();

        FileConversionResponse webpDto = objectMapper.readValue(
                webpRes.getResponse().getContentAsString(), FileConversionResponse.class);

        byte[] downloadedWebp = mockMvc.perform(get(webpDto.downloadUrl()).session(sessionA))
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsByteArray();
        assertThat(ImageIO.read(new ByteArrayInputStream(downloadedWebp)).getWidth()).isEqualTo(80);

        // Convert PNG -> JPG with resize
        FileConversionRequest toJpg = new FileConversionRequest();
        toJpg.setFileId(sourceId);
        toJpg.setTargetFormat("jpg");
        toJpg.setWidth(60);
        toJpg.setMaintainAspectRatio(true);

        MvcResult jpgRes = mockMvc.perform(post("/api/files/convert")
                        .session(sessionA)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(toJpg)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.outputWidth").value(60))
                .andExpect(jsonPath("$.outputHeight").value(40))
                .andReturn();

        FileConversionResponse jpgDto = objectMapper.readValue(
                jpgRes.getResponse().getContentAsString(), FileConversionResponse.class);

        // Session B cannot access Session A's files
        MockHttpSession sessionB = new MockHttpSession();
        mockMvc.perform(get(jpgDto.downloadUrl()).session(sessionB))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.error").value(containsString("Access denied")));

        // Clear Session A files
        mockMvc.perform(post("/api/files/clear").session(sessionA))
                .andExpect(status().isOk());
        mockMvc.perform(get(jpgDto.downloadUrl()).session(sessionA))
                .andExpect(status().isBadRequest());
    }

    @Test
    void rejectsEmptyExecutableTraversalSpoofedAndCorruptedUploads() throws Exception {
        MockHttpSession session = new MockHttpSession();

        // Empty
        mockMvc.perform(multipart("/api/files/upload")
                        .file(new MockMultipartFile("files", "empty.png", "image/png", new byte[0]))
                        .session(session))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.error").value(containsString("empty")));

        // Executable
        mockMvc.perform(multipart("/api/files/upload")
                        .file(new MockMultipartFile("files", "malware.exe", "application/octet-stream", "MZtest".getBytes()))
                        .session(session))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.error").value(containsString("Executable")));

        // Path traversal
        mockMvc.perform(multipart("/api/files/upload")
                        .file(new MockMultipartFile("files", "../secret.png", "image/png", "data".getBytes()))
                        .session(session))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.error").value(containsString("path traversal")));

        // Spoofed extension (text disguised as .png)
        mockMvc.perform(multipart("/api/files/upload")
                        .file(new MockMultipartFile("files", "fake.png", "image/png", "not-an-image".getBytes(StandardCharsets.UTF_8)))
                        .session(session))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.error").value(containsString("Invalid or corrupted")));

        // Corrupted PNG (PNG header only)
        byte[] brokenPng = new byte[]{(byte) 0x89, 0x50, 0x4E, 0x47, 0x0D, 0x0A, 0x1A, 0x0A, 0x00, 0x01};
        mockMvc.perform(multipart("/api/files/upload")
                        .file(new MockMultipartFile("files", "broken.png", "image/png", brokenPng))
                        .session(session))
                .andExpect(status().isBadRequest());
    }

    @Test
    void rejectsOutOfBoundsCropAndCleansUpExpiredFiles() throws Exception {
        String sessionId = "crop-cleanup-session";
        byte[] jpgBytes = createSampleImageBytes("jpg", 50, 50);
        MockMultipartFile file = new MockMultipartFile("files", "photo.jpg", "image/jpeg", jpgBytes);
        var stored = storageService.saveUploadedFile(file, sessionId, "photo.jpg", "jpg", "image/jpeg");

        FileConversionRequest badCrop = new FileConversionRequest();
        badCrop.setFileId(stored.fileId());
        badCrop.setTargetFormat("png");
        badCrop.setCropX(40);
        badCrop.setCropY(40);
        badCrop.setCropWidth(20);
        badCrop.setCropHeight(20);

        assertThatThrownBy(() -> imageConversionService.convert(badCrop, sessionId))
                .isInstanceOf(FileConversionException.class)
                .hasMessageContaining("exceeds image bounds");

        // Cleanup files older than future cutoff removes the stored file
        int cleaned = storageService.cleanupFilesOlderThan(Instant.now().plus(1, ChronoUnit.MINUTES));
        assertThat(cleaned).isGreaterThanOrEqualTo(1);
    }
}
