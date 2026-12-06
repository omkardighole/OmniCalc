package com.mintues.conv.minutes_converter.service;

import com.mintues.conv.minutes_converter.enums.CalculatorType;
import com.mintues.conv.minutes_converter.exception.InvalidConversionException;
import com.mintues.conv.minutes_converter.model.CalculatorRequest;
import com.mintues.conv.minutes_converter.model.CalculatorResult;
import com.mintues.conv.minutes_converter.model.CalculatorResult.MetricItem;
import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.List;
import org.springframework.stereotype.Service;

/**
 * Calculates single and sequential multiple discounts, final selling price, and total savings.
 */
@Service
public class DiscountCalculatorService {

    private static final BigDecimal HUNDRED = new BigDecimal("100");

    public CalculatorResult calculate(CalculatorRequest request) {
        BigDecimal originalPrice = ConversionUtils.requireNonNegative(
                ConversionUtils.parseDecimal(request.getOriginalPrice(), "Original price"),
                "Original price");

        String rawRates = ConversionUtils.requireNonBlank(request.getDiscountRates(), "Discount percentage(s)");
        String[] tokens = rawRates.split("[,\\s]+");

        BigDecimal currentPrice = originalPrice;
        List<List<String>> rows = new ArrayList<>();
        StringBuilder stepsBuilder = new StringBuilder();
        int stepIndex = 1;

        for (String token : tokens) {
            if (token.isEmpty()) {
                continue;
            }
            BigDecimal rate = ConversionUtils.requireNonNegative(
                    ConversionUtils.parseDecimal(token.replace("%", ""), "Discount percentage"),
                    "Discount percentage");
            if (rate.compareTo(HUNDRED) > 0) {
                throw new InvalidConversionException("Each discount percentage must be between 0% and 100%.");
            }

            BigDecimal stepSavings = currentPrice.multiply(rate, ConversionUtils.PRECISION)
                    .divide(HUNDRED, ConversionUtils.PRECISION);
            BigDecimal nextPrice = currentPrice.subtract(stepSavings);

            rows.add(List.of(
                    "Discount #" + stepIndex + " (" + rate.stripTrailingZeros().toPlainString() + "%)",
                    fmt(currentPrice, request),
                    fmt(stepSavings, request),
                    fmt(nextPrice, request)));

            if (stepIndex > 1) {
                stepsBuilder.append(" -> ");
            }
            stepsBuilder.append(String.format("%s - %s%% = %s",
                    fmt(currentPrice, request),
                    rate.stripTrailingZeros().toPlainString(),
                    fmt(nextPrice, request)));

            currentPrice = nextPrice;
            stepIndex++;
        }

        if (rows.isEmpty()) {
            throw new InvalidConversionException("Enter at least one discount percentage (e.g. 20 or 20, 10).");
        }

        BigDecimal totalSavings = originalPrice.subtract(currentPrice);
        BigDecimal effectiveSavingsPct = originalPrice.compareTo(BigDecimal.ZERO) > 0
                ? totalSavings.divide(originalPrice, ConversionUtils.PRECISION).multiply(HUNDRED, ConversionUtils.PRECISION)
                : BigDecimal.ZERO;

        return new CalculatorResult(
                CalculatorType.DISCOUNT.getDisplayName(),
                "Final Selling Price",
                fmt(currentPrice, request),
                List.of(
                        new MetricItem("Original Price", fmt(originalPrice, request)),
                        new MetricItem("You Save (Amount)", fmt(totalSavings, request)),
                        new MetricItem("Effective Savings", fmt(effectiveSavingsPct, request) + "%")),
                "Final Price = Original Price × ∏ (1 - discount_i / 100)",
                stepsBuilder.toString(),
                "Multiple discounts are applied sequentially (e.g., 20%, 10% equals 28% combined, not 30%).",
                List.of("Step", "Price Before", "Discount Amount", "Price After"),
                rows,
                null);
    }

    private String fmt(BigDecimal value, CalculatorRequest request) {
        return ConversionUtils.formatWithSettings(
                value, request.getPrecision(), request.getRoundingMode(), request.getNotation());
    }
}
