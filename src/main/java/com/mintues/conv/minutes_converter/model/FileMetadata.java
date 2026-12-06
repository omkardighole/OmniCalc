package com.mintues.conv.minutes_converter.model;

import java.util.List;

/**
 * Metadata and preview details inspected from an uploaded file before conversion.
 */
public record FileMetadata(
        String fileId,
        String originalFilename,
        String detectedFormat,
        String mimeType,
        long fileSizeBytes,
        String formattedSize,
        Integer width,
        Integer height,
        String previewUrl,
        Integer pageCount,
        Integer sheetCount,
        List<String> sheetNames,
        Boolean encrypted,
        String durationDisplay,
        List<List<String>> previewRows) {

    public FileMetadata(
            String fileId,
            String originalFilename,
            String detectedFormat,
            String mimeType,
            long fileSizeBytes,
            String formattedSize,
            Integer width,
            Integer height,
            String previewUrl) {
        this(fileId, originalFilename, detectedFormat, mimeType, fileSizeBytes, formattedSize,
                width, height, previewUrl, null, null, List.of(), false, null, List.of());
    }
}
