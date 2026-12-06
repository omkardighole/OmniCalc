package com.mintues.conv.minutes_converter.model;

/**
 * Standard response DTO returned by Universal Converter services, including formula and step-by-step breakdown.
 */
public record UniversalConversionResult(
        String categoryName,
        String inputValue,
        String sourceUnit,
        String targetUnit,
        String formattedResult,
        String note,
        String formula,
        String factorDisplay,
        String calculationSteps) {

    public UniversalConversionResult(
            String categoryName,
            String inputValue,
            String sourceUnit,
            String targetUnit,
            String formattedResult,
            String note) {
        this(categoryName, inputValue, sourceUnit, targetUnit, formattedResult, note, "", "", "");
    }
}
