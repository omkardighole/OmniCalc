package com.mintues.conv.minutes_converter.service;

import com.mintues.conv.minutes_converter.enums.ConversionCategory;
import com.mintues.conv.minutes_converter.exception.InvalidConversionException;
import com.mintues.conv.minutes_converter.model.ConversionRequest;
import com.mintues.conv.minutes_converter.model.UnitOption;
import com.mintues.conv.minutes_converter.model.UniversalConversionResult;
import java.math.BigDecimal;
import java.util.List;
import org.springframework.stereotype.Service;

/**
 * Handles Temperature conversions (Category D) across Celsius, Fahrenheit, Kelvin, and Rankine.
 */
@Service
public class TemperatureConversionService {

    private static final BigDecimal NINE_FIFTHS = new BigDecimal("1.8");
    private static final BigDecimal THIRTY_TWO = new BigDecimal("32");
    private static final BigDecimal KELVIN_OFFSET = new BigDecimal("273.15");
    private static final BigDecimal RANKINE_OFFSET = new BigDecimal("459.67");

    private static final List<UnitOption> UNITS = List.of(
            new UnitOption("C", "Celsius (°C)"),
            new UnitOption("F", "Fahrenheit (°F)"),
            new UnitOption("K", "Kelvin (K)"),
            new UnitOption("R", "Rankine (°R)")
    );

    public List<UnitOption> getUnits() {
        return UNITS;
    }

    public UniversalConversionResult convert(ConversionRequest request) {
        String source = ConversionUtils.requireNonBlank(request.getSourceUnit(), "Source unit");
        String target = ConversionUtils.requireNonBlank(request.getTargetUnit(), "Target unit");
        BigDecimal input = ConversionUtils.parseDecimal(request.getValue(), "Temperature");

        BigDecimal celsius = toCelsius(input, source);
        if (celsius.compareTo(KELVIN_OFFSET.negate()) < 0) {
            throw new InvalidConversionException("Temperature cannot be below absolute zero (-273.15 °C / 0 K).");
        }

        BigDecimal result = fromCelsius(celsius, target);
        String formattedNum = ConversionUtils.formatWithRequest(result, request);
        String formula = getFormula(source, target);
        String steps = String.format("Input %s °%s -> Celsius = %s °C -> %s °%s",
                input.stripTrailingZeros().toPlainString(),
                source,
                ConversionUtils.formatWithRequest(celsius, request),
                formattedNum,
                target);

        return new UniversalConversionResult(
                ConversionCategory.TEMPERATURE.getDisplayName(),
                input.stripTrailingZeros().toPlainString(),
                source,
                target,
                formattedNum + " °" + target,
                "Validated against absolute zero (0 K / -273.15 °C).",
                formula,
                "Offset + Scale (9/5 = 1.8)",
                steps);
    }

    private String getFormula(String source, String target) {
        if (source.equals(target)) {
            return target + " = " + source;
        }
        return switch (source + "->" + target) {
            case "C->F" -> "°F = (°C × 9/5) + 32";
            case "F->C" -> "°C = (°F - 32) × 5/9";
            case "C->K" -> "K = °C + 273.15";
            case "K->C" -> "°C = K - 273.15";
            case "F->K" -> "K = ((°F - 32) × 5/9) + 273.15";
            case "K->F" -> "°F = ((K - 273.15) × 9/5) + 32";
            case "K->R" -> "°R = K × 1.8";
            case "R->K" -> "K = °R / 1.8";
            default -> "Convert " + source + " -> °C -> " + target;
        };
    }

    private BigDecimal toCelsius(BigDecimal value, String unit) {
        return switch (unit) {
            case "C" -> value;
            case "F" -> value.subtract(THIRTY_TWO).divide(NINE_FIFTHS, ConversionUtils.PRECISION);
            case "K" -> value.subtract(KELVIN_OFFSET);
            case "R" -> value.divide(NINE_FIFTHS, ConversionUtils.PRECISION).subtract(KELVIN_OFFSET);
            default -> throw new InvalidConversionException("Unsupported temperature unit: " + unit);
        };
    }

    private BigDecimal fromCelsius(BigDecimal celsius, String unit) {
        return switch (unit) {
            case "C" -> celsius;
            case "F" -> celsius.multiply(NINE_FIFTHS, ConversionUtils.PRECISION).add(THIRTY_TWO);
            case "K" -> celsius.add(KELVIN_OFFSET);
            case "R" -> celsius.multiply(NINE_FIFTHS, ConversionUtils.PRECISION)
                    .add(THIRTY_TWO)
                    .add(RANKINE_OFFSET);
            default -> throw new InvalidConversionException("Unsupported temperature unit: " + unit);
        };
    }
}
