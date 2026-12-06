package com.mintues.conv.minutes_converter.exception;

import com.mintues.conv.minutes_converter.controller.AiController;
import java.util.Map;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.client.ResourceAccessException;
import org.springframework.web.client.RestClientException;

/**
 * Handles JSON error responses for Omni AI endpoints cleanly without exposing sensitive stack traces or keys.
 */
@RestControllerAdvice(assignableTypes = AiController.class)
public class AiExceptionHandler {

    public static class AiRateLimitException extends RuntimeException {
        public AiRateLimitException(String message) {
            super(message);
        }
    }

    @ExceptionHandler(InvalidConversionException.class)
    public ResponseEntity<Map<String, Object>> handleBadInput(InvalidConversionException ex) {
        return ResponseEntity.status(HttpStatus.BAD_REQUEST)
                .body(Map.of("error", ex.getMessage()));
    }

    @ExceptionHandler(AiRateLimitException.class)
    public ResponseEntity<Map<String, Object>> handleRateLimit(AiRateLimitException ex) {
        return ResponseEntity.status(HttpStatus.TOO_MANY_REQUESTS)
                .body(Map.of("error", ex.getMessage()));
    }

    @ExceptionHandler(ResourceAccessException.class)
    public ResponseEntity<Map<String, Object>> handleTimeout(ResourceAccessException ex) {
        return ResponseEntity.status(HttpStatus.GATEWAY_TIMEOUT)
                .body(Map.of("error", "Omni AI timed out while contacting the AI provider. Please try again."));
    }

    @ExceptionHandler(RestClientException.class)
    public ResponseEntity<Map<String, Object>> handleProviderError(RestClientException ex) {
        return ResponseEntity.status(HttpStatus.SERVICE_UNAVAILABLE)
                .body(Map.of("error", "Omni AI provider is temporarily unavailable or rate-limited. All calculators and converters still work normally."));
    }
}
