package com.mintues.conv.minutes_converter.exception;

/**
 * Thrown when an uploaded file fails security validation, format detection, size limits, or conversion.
 */
public class FileConversionException extends RuntimeException {

    public FileConversionException(String message) {
        super(message);
    }

    public FileConversionException(String message, Throwable cause) {
        super(message, cause);
    }
}
