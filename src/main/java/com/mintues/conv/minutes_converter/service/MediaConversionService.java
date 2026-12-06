package com.mintues.conv.minutes_converter.service;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.mintues.conv.minutes_converter.exception.FileConversionException;
import com.mintues.conv.minutes_converter.model.ConversionStatus;
import com.mintues.conv.minutes_converter.model.FileConversionRequest;
import com.mintues.conv.minutes_converter.model.FileConversionResponse;
import com.mintues.conv.minutes_converter.service.FileStorageService.StoredFile;
import java.io.IOException;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.TimeUnit;
import org.springframework.stereotype.Service;

/**
 * Handles Audio and Video conversions, trimming, compression, thumbnail extraction,
 * and metadata inspection via FFmpeg/FFprobe when installed on the server.
 */
@Service
public class MediaConversionService {

    private static final Set<String> AUDIO_TARGETS = Set.of("mp3", "wav", "ogg", "aac", "flac", "m4a");
    private static final Set<String> VIDEO_TARGETS = Set.of("mp4", "avi", "mkv", "mov", "webm", "gif", "jpg");

    private final BinaryAvailabilityService binaryService;
    private final FileStorageService storageService;
    private final FileDetectionService detectionService;
    private final ObjectMapper objectMapper;

    public MediaConversionService(
            BinaryAvailabilityService binaryService,
            FileStorageService storageService,
            FileDetectionService detectionService,
            ObjectMapper objectMapper) {
        this.binaryService = binaryService;
        this.storageService = storageService;
        this.detectionService = detectionService;
        this.objectMapper = objectMapper;
    }

    public Map<String, Object> probeMetadata(String fileId, String sessionId) {
        StoredFile source = storageService.getOwnedFile(fileId, sessionId);
        if (!binaryService.getCapabilities().ffprobeAvailable()) {
            throw new FileConversionException("FFprobe is not installed on this server.");
        }
        try {
            Process p = new ProcessBuilder(
                    binaryService.getFfprobeBinary(),
                    "-v", "quiet",
                    "-print_format", "json",
                    "-show_format", "-show_streams",
                    source.path().toString())
                    .redirectErrorStream(true)
                    .start();
            String json = new String(p.getInputStream().readAllBytes());
            p.waitFor(10, TimeUnit.SECONDS);
            JsonNode root = objectMapper.readTree(json);
            String duration = root.path("format").path("duration").asText("unknown");
            String bitrate = root.path("format").path("bit_rate").asText("unknown");
            return Map.of("durationSeconds", duration, "bitrate", bitrate);
        } catch (Exception ex) {
            throw new FileConversionException("Unable to inspect media metadata: " + ex.getMessage(), ex);
        }
    }

    public FileConversionResponse convert(FileConversionRequest request, String sessionId) {
        if (!binaryService.isFfmpegAvailable()) {
            throw new FileConversionException(
                    "FFmpeg is not installed on this host. Audio & Video conversions require FFmpeg (see included Dockerfile for cloud deployment).");
        }

        StoredFile source = storageService.getOwnedFile(request.getFileId(), sessionId);
        String target = detectionService.normalizeFormat(request.getTargetFormat());
        if (!AUDIO_TARGETS.contains(target) && !VIDEO_TARGETS.contains(target)) {
            throw new FileConversionException("Unsupported media target format: ." + target);
        }

        String outName = replaceExtension(source.originalFilename(), target);
        Path outPath = storageService.allocateOutputPath(sessionId, outName);

        List<String> cmd = buildFfmpegCommand(source.path(), outPath, target, request);
        try {
            Process p = new ProcessBuilder(cmd).redirectErrorStream(true).start();
            String log = new String(p.getInputStream().readAllBytes());
            boolean finished = p.waitFor(60, TimeUnit.SECONDS);
            if (!finished) {
                p.destroyForcibly();
                throw new FileConversionException("FFmpeg media conversion timed out after 60 seconds.");
            }
            if (p.exitValue() != 0) {
                throw new FileConversionException("FFmpeg failed to convert media file.");
            }
        } catch (InterruptedException ex) {
            Thread.currentThread().interrupt();
            throw new FileConversionException("FFmpeg conversion interrupted.", ex);
        } catch (IOException ex) {
            throw new FileConversionException("Unable to run FFmpeg: " + ex.getMessage(), ex);
        }

        StoredFile generated = storageService.registerGeneratedFile(
                sessionId, outName, target, detectionService.getMimeType(target), outPath);
        long orig = source.sizeBytes();
        long conv = generated.sizeBytes();
        boolean smaller = conv < orig;
        long saved = Math.max(orig - conv, 0);
        double pct = orig > 0 && smaller ? Math.round(((double) saved / orig) * 1000.0) / 10.0 : 0.0;

        return new FileConversionResponse(
                ConversionStatus.COMPLETED, source.fileId(), generated.fileId(), generated.originalFilename(),
                "/api/files/download/" + generated.fileId(),
                "jpg".equals(target) ? "/api/files/preview/" + generated.fileId() : "",
                orig, conv, saved, pct, smaller, null, null,
                "Converted media to " + target.toUpperCase(Locale.ROOT) + " via FFmpeg.");
    }

    private List<String> buildFfmpegCommand(
            Path input, Path output, String target, FileConversionRequest req) {
        List<String> cmd = new ArrayList<>();
        cmd.add(binaryService.getFfmpegBinary());
        cmd.add("-y");

        if (req.getStartTime() != null && req.getStartTime().matches("^[0-9:.]+$")) {
            cmd.add("-ss");
            cmd.add(req.getStartTime());
        }
        cmd.add("-i");
        cmd.add(input.toString());

        if (req.getDurationSeconds() != null && req.getDurationSeconds().matches("^[0-9]+(\\.[0-9]+)?$")) {
            cmd.add("-t");
            cmd.add(req.getDurationSeconds());
        }

        if ("jpg".equals(target)) {
            cmd.add("-vframes");
            cmd.add("1");
        } else if (AUDIO_TARGETS.contains(target)) {
            cmd.add("-vn");
            if (req.getBitrate() != null && req.getBitrate().matches("^\\d+k$")) {
                cmd.add("-b:a");
                cmd.add(req.getBitrate());
            }
            if (req.getSampleRate() != null && req.getSampleRate() >= 8000 && req.getSampleRate() <= 192000) {
                cmd.add("-ar");
                cmd.add(String.valueOf(req.getSampleRate()));
            }
        } else {
            if (req.getResolution() != null && req.getResolution().matches("^\\d{3,4}x\\d{3,4}$")) {
                cmd.add("-s");
                cmd.add(req.getResolution());
            }
            if (req.getFps() != null && req.getFps() >= 1 && req.getFps() <= 120) {
                cmd.add("-r");
                cmd.add(String.valueOf(req.getFps()));
            }
        }

        cmd.add(output.toString());
        return cmd;
    }

    private String replaceExtension(String originalFilename, String newExt) {
        int idx = originalFilename.lastIndexOf('.');
        String base = idx > 0 ? originalFilename.substring(0, idx) : originalFilename;
        return base + "." + newExt;
    }
}
