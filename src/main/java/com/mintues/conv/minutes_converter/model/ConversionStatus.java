package com.mintues.conv.minutes_converter.model;

/**
 * Tracks lifecycle status of a file conversion operation.
 */
public enum ConversionStatus {
    PENDING,
    PROCESSING,
    COMPLETED,
    FAILED,
    CANCELLED
}
