package com.mintues.conv.minutes_converter.config;

import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.scheduling.annotation.EnableScheduling;

/**
 * Configures temporary storage limits, retention period, concurrency cap,
 * and background cleanup scheduling for File Studio.
 */
@Configuration
@EnableScheduling
public class FileConversionConfig {

    private final Path tempDirectory;
    private final long maxFileSizeBytes;
    private final int maxBatchFiles;
    private final long retentionMinutes;
    private final long conversionTimeoutSeconds;

    public FileConversionConfig(
            @Value("${app.file-studio.temp-dir:#{systemProperties['java.io.tmpdir'] + '/omnicalc-file-studio'}}") String tempDir,
            @Value("${app.file-studio.max-file-size-bytes:26214400}") long maxFileSizeBytes,
            @Value("${app.file-studio.max-batch-files:10}") int maxBatchFiles,
            @Value("${app.file-studio.retention-minutes:30}") long retentionMinutes,
            @Value("${app.file-studio.conversion-timeout-seconds:30}") long conversionTimeoutSeconds) {
        this.tempDirectory = Paths.get(tempDir).toAbsolutePath().normalize();
        this.maxFileSizeBytes = maxFileSizeBytes;
        this.maxBatchFiles = maxBatchFiles;
        this.retentionMinutes = retentionMinutes;
        this.conversionTimeoutSeconds = conversionTimeoutSeconds;
    }

    public Path getTempDirectory() {
        return tempDirectory;
    }

    public long getMaxFileSizeBytes() {
        return maxFileSizeBytes;
    }

    public int getMaxBatchFiles() {
        return maxBatchFiles;
    }

    public long getRetentionMinutes() {
        return retentionMinutes;
    }

    public long getConversionTimeoutSeconds() {
        return conversionTimeoutSeconds;
    }

    @Bean(destroyMethod = "shutdown")
    public ExecutorService fileConversionExecutor() {
        return Executors.newFixedThreadPool(2);
    }
}
