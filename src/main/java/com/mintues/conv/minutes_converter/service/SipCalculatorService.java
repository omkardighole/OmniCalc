package com.mintues.conv.minutes_converter.service;

import com.mintues.conv.minutes_converter.enums.CalculatorType;
import com.mintues.conv.minutes_converter.exception.InvalidConversionException;
import com.mintues.conv.minutes_converter.model.CalculatorRequest;
import com.mintues.conv.minutes_converter.model.CalculatorResult;
import com.mintues.conv.minutes_converter.model.CalculatorResult.ChartData;
import com.mintues.conv.minutes_converter.model.CalculatorResult.MetricItem;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.ArrayList;
import java.util.List;
import org.springframework.stereotype.Service;

/**
 * Calculates Systematic Investment Plan (SIP) future value, invested principal,
 * estimated returns, yearly progression, and growth chart data.
 */
@Service
public class SipCalculatorService {

    private static final BigDecimal TWELVE_HUNDRED = new BigDecimal("1200");

    public CalculatorResult calculate(CalculatorRequest request) {
        BigDecimal monthlyInvestment = ConversionUtils.requirePositive(
                ConversionUtils.parseDecimal(request.getPrincipal(), "Monthly investment"),
                "Monthly investment");
        BigDecimal annualRate = ConversionUtils.requireNonNegative(
                ConversionUtils.parseDecimal(request.getAnnualRate(), "Expected annual return rate"),
                "Expected annual return rate");
        if (annualRate.compareTo(new BigDecimal("100")) > 0) {
            throw new InvalidConversionException("Expected annual return rate cannot exceed 100%.");
        }

        int tenureInput = ConversionUtils.parseIntInRange(request.getTenure(), 1, 600, "Investment duration");
        int months = "YEARS".equalsIgnoreCase(request.getTenureUnit()) ? tenureInput * 12 : tenureInput;
        if (months > 600) {
            throw new InvalidConversionException("Investment duration cannot exceed 600 months (50 years).");
        }

        BigDecimal monthlyRate = annualRate.divide(TWELVE_HUNDRED, ConversionUtils.PRECISION);
        BigDecimal futureValue = computeSipValue(monthlyInvestment, monthlyRate, months);
        BigDecimal totalInvested = monthlyInvestment.multiply(BigDecimal.valueOf(months));
        BigDecimal estimatedReturns = futureValue.subtract(totalInvested);

        List<String> chartLabels = new ArrayList<>();
        List<BigDecimal> investedSeries = new ArrayList<>();
        List<BigDecimal> valueSeries = new ArrayList<>();
        List<List<String>> tableRows = new ArrayList<>();

        int totalYears = (int) Math.ceil(months / 12.0);
        for (int year = 1; year <= totalYears; year++) {
            int m = Math.min(year * 12, months);
            BigDecimal investedAtYear = monthlyInvestment.multiply(BigDecimal.valueOf(m));
            BigDecimal valueAtYear = computeSipValue(monthlyInvestment, monthlyRate, m);
            BigDecimal gainAtYear = valueAtYear.subtract(investedAtYear);

            String label = m == year * 12 ? "Year " + year : "Month " + m;
            chartLabels.add(label);
            investedSeries.add(investedAtYear.setScale(2, RoundingMode.HALF_UP));
            valueSeries.add(valueAtYear.setScale(2, RoundingMode.HALF_UP));

            tableRows.add(List.of(
                    label,
                    fmt(investedAtYear, request),
                    fmt(gainAtYear, request),
                    fmt(valueAtYear, request)));
        }

        String formula = "FV = P × [((1 + i)^n - 1) / i] × (1 + i)";
        String steps = String.format(
                "P = %s/month, i = %s/month (%s%% p.a.), n = %d months -> Total Invested = %s, Estimated Value = %s",
                monthlyInvestment.toPlainString(),
                ConversionUtils.formatWithSettings(monthlyRate, "6", "HALF_UP", "STANDARD"),
                annualRate.toPlainString(),
                months,
                fmt(totalInvested, request),
                fmt(futureValue, request));

        ChartData chartData = new ChartData(
                "BAR",
                "Invested Amount vs Estimated Value",
                chartLabels,
                investedSeries,
                valueSeries,
                "Invested",
                "Estimated Value");

        return new CalculatorResult(
                CalculatorType.SIP.getDisplayName(),
                "Estimated Investment Value",
                fmt(futureValue, request),
                List.of(
                        new MetricItem("Total Invested", fmt(totalInvested, request)),
                        new MetricItem("Estimated Returns", fmt(estimatedReturns, request)),
                        new MetricItem("Duration", months + " months")),
                formula,
                steps,
                "Disclaimer: SIP returns are hypothetical estimates assuming constant monthly compounding and are NOT guaranteed.",
                List.of("Period", "Invested Amount", "Estimated Returns", "Total Value"),
                tableRows,
                chartData);
    }

    private BigDecimal computeSipValue(BigDecimal monthlyInvestment, BigDecimal monthlyRate, int months) {
        if (monthlyRate.compareTo(BigDecimal.ZERO) == 0) {
            return monthlyInvestment.multiply(BigDecimal.valueOf(months));
        }
        BigDecimal onePlusI = BigDecimal.ONE.add(monthlyRate);
        BigDecimal factor = onePlusI.pow(months, ConversionUtils.PRECISION)
                .subtract(BigDecimal.ONE)
                .divide(monthlyRate, ConversionUtils.PRECISION)
                .multiply(onePlusI, ConversionUtils.PRECISION);
        return monthlyInvestment.multiply(factor, ConversionUtils.PRECISION);
    }

    private String fmt(BigDecimal value, CalculatorRequest request) {
        return ConversionUtils.formatWithSettings(
                value, request.getPrecision(), request.getRoundingMode(), request.getNotation());
    }
}
