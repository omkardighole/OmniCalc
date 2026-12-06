package com.mintues.conv.minutes_converter.service;

import java.util.concurrent.TimeUnit;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

/**
 * Probes optional external system binaries (FFmpeg, FFprobe, LibreOffice, Tesseract)
 * so File Studio can honestly report capabilities on free-tier cloud deployments.
 */
@Service
public class BinaryAvailabilityService {

    private final String ffmpegBinary;
    private final String ffprobeBinary;
    private final String libreOfficeBinary;
    private final String tesseractBinary;

    public BinaryAvailabilityService(
            @Value("${app.file-studio.ffmpeg-path:ffmpeg}") String ffmpegBinary,
            @Value("${app.file-studio.ffprobe-path:ffprobe}") String ffprobeBinary,
            @Value("${app.file-studio.libreoffice-path:soffice}") String libreOfficeBinary,
            @Value("${app.file-studio.tesseract-path:tesseract}") String tesseractBinary) {
        this.ffmpegBinary = ffmpegBinary;
        this.ffprobeBinary = ffprobeBinary;
        this.libreOfficeBinary = libreOfficeBinary;
        this.tesseractBinary = tesseractBinary;
    }

    public record Capabilities(
            boolean ffmpegAvailable,
            boolean ffprobeAvailable,
            boolean libreOfficeAvailable,
            boolean tesseractAvailable) {
    }

    public Capabilities getCapabilities() {
        return new Capabilities(
                isCommandAvailable(ffmpegBinary, "-version"),
                isCommandAvailable(ffprobeBinary, "-version"),
                isCommandAvailable(libreOfficeBinary, "--version"),
                isCommandAvailable(tesseractBinary, "--version"));
    }

    public String getFfmpegBinary() {
        return ffmpegBinary;
    }

    public String getFfprobeBinary() {
        return ffprobeBinary;
    }

    public String getLibreOfficeBinary() {
        return libreOfficeBinary;
    }

    public String getTesseractBinary() {
        return tesseractBinary;
    }

    public boolean isFfmpegAvailable() {
        return isCommandAvailable(ffmpegBinary, "-version");
    }

    public boolean isLibreOfficeAvailable() {
        return isCommandAvailable(libreOfficeBinary, "--version");
    }

    public boolean isTesseractAvailable() {
        return isCommandAvailable(tesseractBinary, "--version");
    }

    private boolean isCommandAvailable(String binary, String arg) {
        try {
            Process process = new ProcessBuilder(binary, arg)
                    .redirectErrorStream(true)
                    .start();
            boolean finished = process.waitFor(3, TimeUnit.SECONDS);
            if (!finished) {
                process.destroyForcibly();
                return false;
            }
            return process.exitValue() == 0;
        } catch (Exception ex) {
            return false;
        }
    }
}
