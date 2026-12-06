package com.mintues.conv.minutes_converter.controller;

import com.mintues.conv.minutes_converter.model.ConversionResult;
import com.mintues.conv.minutes_converter.service.MinutesConversionService;
import java.util.Map;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.method.annotation.MethodArgumentTypeMismatchException;

/**
 * REST API controller exposing JSON endpoints for converting minutes to years, months, and days.
 */
@RestController
@RequestMapping("/api")
public class MinutesConverterApiController {

    private final MinutesConversionService conversionService;

    public MinutesConverterApiController(MinutesConversionService conversionService) {
        this.conversionService = conversionService;
    }

    public record ConvertRequest(Long minutes) {
    }

    @GetMapping("/convert")
    public ConversionResult convertGet(@RequestParam("minutes") long minutes) {
        return conversionService.convert(minutes);
    }

    @PostMapping("/convert")
    public ConversionResult convertPost(@RequestBody ConvertRequest request) {
        if (request == null || request.minutes() == null) {
            throw new IllegalArgumentException("Field 'minutes' is required.");
        }
        return conversionService.convert(request.minutes());
    }

    @ExceptionHandler(IllegalArgumentException.class)
    public ResponseEntity<Map<String, String>> handleIllegalArgument(IllegalArgumentException ex) {
        return ResponseEntity.status(HttpStatus.BAD_REQUEST)
                .body(Map.of("error", ex.getMessage()));
    }

    @ExceptionHandler(MethodArgumentTypeMismatchException.class)
    public ResponseEntity<Map<String, String>> handleTypeMismatch(MethodArgumentTypeMismatchException ex) {
        return ResponseEntity.status(HttpStatus.BAD_REQUEST)
                .body(Map.of("error", "Parameter 'minutes' must be a valid integer."));
    }
}
