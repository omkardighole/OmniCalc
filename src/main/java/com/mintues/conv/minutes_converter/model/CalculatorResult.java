package com.mintues.conv.minutes_converter.model;

import java.math.BigDecimal;
import java.util.List;

/**
 * Structured calculation response used by all 8 calculator services and rendered in calculator.html.
 */
public record CalculatorResult(
        String calculatorTitle,
        String primaryLabel,
        String primaryValue,
        List<MetricItem> metrics,
        String formula,
        String calculationSteps,
        String disclaimer,
        List<String> tableHeaders,
        List<List<String>> tableRows,
        ChartData chartData) {

    public record MetricItem(String label, String value) {
    }

    public record ChartData(
            String type,
            String title,
            List<String> labels,
            List<BigDecimal> primarySeries,
            List<BigDecimal> secondarySeries,
            String primaryLabel,
            String secondaryLabel) {
    }
}
