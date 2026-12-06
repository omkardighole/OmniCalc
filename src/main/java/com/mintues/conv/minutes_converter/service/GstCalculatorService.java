package com.mintues.conv.minutes_converter.service;

import com.mintues.conv.minutes_converter.enums.CalculatorType;
import com.mintues.conv.minutes_converter.exception.InvalidConversionException;
import com.mintues.conv.minutes_converter.model.CalculatorRequest;
import com.mintues.conv.minutes_converter.model.CalculatorResult;
import com.mintues.conv.minutes_converter.model.CalculatorResult.MetricItem;
import java.math.BigDecimal;
import java.util.List;
import org.springframework.stereotype.Service;

/**
 * Calculates GST-exclusive and GST-inclusive amounts with CGST, SGST, and IGST splits.
 */
@Service
public class GstCalculatorService {

    private static final BigDecimal HUNDRED = new BigDecimal("100");
    private static final BigDecimal TWO = new BigDecimal("2");

    public CalculatorResult calculate(CalculatorRequest request) {
        BigDecimal inputAmount = ConversionUtils.requireNonNegative(
                ConversionUtils.parseDecimal(request.getAmount(), "Amount"),
                "Amount");

        String rateRaw = "CUSTOM".equalsIgnoreCase(request.getGstRate())
                ? request.getCustomGstRate()
                : request.getGstRate();
        BigDecimal rate = ConversionUtils.requireNonNegative(
                ConversionUtils.parseDecimal(rateRaw, "GST rate"),
                "GST rate");
        if (rate.compareTo(HUNDRED) > 0) {
            throw new InvalidConversionException("GST rate cannot exceed 100%.");
        }

        boolean isInclusive = "INCLUSIVE".equalsIgnoreCase(request.getGstType());
        boolean isInterState = "INTER_STATE".equalsIgnoreCase(request.getTransactionType());

        BigDecimal baseAmount;
        BigDecimal gstAmount;
        BigDecimal totalAmount;
        String formula;
        String steps;

        if (isInclusive) {
            BigDecimal divisor = BigDecimal.ONE.add(rate.divide(HUNDRED, ConversionUtils.PRECISION));
            baseAmount = inputAmount.divide(divisor, ConversionUtils.PRECISION);
            gstAmount = inputAmount.subtract(baseAmount);
            totalAmount = inputAmount;
            formula = "Base = Total / (1 + Rate/100); GST = Total - Base";
            steps = String.format(
                    "%s / (1 + %s/100) = Base %s; GST = %s - %s = %s",
                    inputAmount.toPlainString(),
                    rate.toPlainString(),
                    fmt(baseAmount, request),
                    inputAmount.toPlainString(),
                    fmt(baseAmount, request),
                    fmt(gstAmount, request));
        } else {
            baseAmount = inputAmount;
            gstAmount = baseAmount.multiply(rate, ConversionUtils.PRECISION).divide(HUNDRED, ConversionUtils.PRECISION);
            totalAmount = baseAmount.add(gstAmount);
            formula = "GST = Amount × (Rate / 100); Total = Amount + GST";
            steps = String.format(
                    "%s × (%s / 100) = %s GST; Total = %s + %s = %s",
                    baseAmount.toPlainString(),
                    rate.toPlainString(),
                    fmt(gstAmount, request),
                    baseAmount.toPlainString(),
                    fmt(gstAmount, request),
                    fmt(totalAmount, request));
        }

        BigDecimal cgst = isInterState ? BigDecimal.ZERO : gstAmount.divide(TWO, ConversionUtils.PRECISION);
        BigDecimal sgst = isInterState ? BigDecimal.ZERO : gstAmount.divide(TWO, ConversionUtils.PRECISION);
        BigDecimal igst = isInterState ? gstAmount : BigDecimal.ZERO;

        List<List<String>> rows = List.of(
                List.of("Base / Net Amount", fmt(baseAmount, request)),
                List.of("CGST (" + (isInterState ? "0%" : formatHalf(rate) + "%") + ")", fmt(cgst, request)),
                List.of("SGST (" + (isInterState ? "0%" : formatHalf(rate) + "%") + ")", fmt(sgst, request)),
                List.of("IGST (" + (isInterState ? rate.stripTrailingZeros().toPlainString() + "%" : "0%") + ")", fmt(igst, request)),
                List.of("Total GST (" + rate.stripTrailingZeros().toPlainString() + "%)", fmt(gstAmount, request)),
                List.of("Final Amount (Incl. GST)", fmt(totalAmount, request)));

        return new CalculatorResult(
                CalculatorType.GST.getDisplayName(),
                isInclusive ? "Base Amount (Excl. GST)" : "Final Amount (Incl. GST)",
                fmt(isInclusive ? baseAmount : totalAmount, request),
                List.of(
                        new MetricItem("Base Amount", fmt(baseAmount, request)),
                        new MetricItem("Total GST", fmt(gstAmount, request)),
                        new MetricItem("CGST / SGST", fmt(cgst, request) + " / " + fmt(sgst, request)),
                        new MetricItem("IGST", fmt(igst, request))),
                formula,
                steps,
                isInterState
                        ? "Inter-state transaction: entire GST applies as IGST."
                        : "Intra-state transaction: GST splits equally into CGST and SGST.",
                List.of("Component", "Amount"),
                rows,
                null);
    }

    private String formatHalf(BigDecimal rate) {
        return rate.divide(TWO, ConversionUtils.PRECISION).stripTrailingZeros().toPlainString();
    }

    private String fmt(BigDecimal value, CalculatorRequest request) {
        return ConversionUtils.formatWithSettings(
                value, request.getPrecision(), request.getRoundingMode(), request.getNotation());
    }
}
