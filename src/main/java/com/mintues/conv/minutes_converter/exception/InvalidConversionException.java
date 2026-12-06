package com.mintues.conv.minutes_converter.exception;

/**
 * Thrown when a user provides invalid conversion input, unsupported units, or an unknown category.
 */
public class InvalidConversionException extends RuntimeException {

    public InvalidConversionException(String message) {
        super(message);
    }

    public InvalidConversionException(String message, Throwable cause) {
        super(message, cause);
    }
}
