package com.mintues.conv.minutes_converter.model;

/**
 * Response DTO returned after converting or optimizing a file, including honest compression statistics.
 */
public record FileConversionResponse(
        ConversionStatus status,
        String sourceFileId,
        String outputFileId,
        String outputFilename,
        String downloadUrl,
        String previewUrl,
        long originalSizeBytes,
        long convertedSizeBytes,
        long spaceSavedBytes,
        double compressionPercent,
        boolean compressedSmaller,
        Integer outputWidth,
        Integer outputHeight,
        String message) {
}
