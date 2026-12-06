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
 * Calculates adult Body Mass Index (BMI) from cm or ft/in and kg or lb.
 */
@Service
public class BmiCalculatorService {

    private static final BigDecimal HUNDRED = new BigDecimal("100");
    private static final BigDecimal TWELVE = new BigDecimal("12");
    private static final BigDecimal METERS_PER_INCH = new BigDecimal("0.0254");
    private static final BigDecimal KG_PER_POUND = new BigDecimal("0.45359237");

    public CalculatorResult calculate(CalculatorRequest request) {
        BigDecimal heightMeters = resolveHeightInMeters(request);
        BigDecimal weightKg = resolveWeightInKg(request);

        BigDecimal heightSquared = heightMeters.multiply(heightMeters, ConversionUtils.PRECISION);
        BigDecimal bmi = weightKg.divide(heightSquared, ConversionUtils.PRECISION);

        String formattedBmi = ConversionUtils.formatWithSettings(
                bmi, request.getPrecision(), request.getRoundingMode(), request.getNotation());
        String category = classifyAdultBmi(bmi);

        String formula = "BMI = weight (kg) / [height (m)]²";
        String steps = String.format(
                "%s kg / (%s m)² = %s / %s = %s",
                ConversionUtils.formatWithSettings(weightKg, "4", "HALF_UP", "STANDARD"),
                ConversionUtils.formatWithSettings(heightMeters, "4", "HALF_UP", "STANDARD"),
                ConversionUtils.formatWithSettings(weightKg, "4", "HALF_UP", "STANDARD"),
                ConversionUtils.formatWithSettings(heightSquared, "4", "HALF_UP", "STANDARD"),
                formattedBmi);

        return new CalculatorResult(
                CalculatorType.BMI.getDisplayName(),
                "Body Mass Index (BMI)",
                formattedBmi,
                List.of(
                        new MetricItem("Category", category),
                        new MetricItem("Weight (kg)", ConversionUtils.formatWithSettings(weightKg, "2", "HALF_UP", "STANDARD") + " kg"),
                        new MetricItem("Height (m)", ConversionUtils.formatWithSettings(heightMeters, "2", "HALF_UP", "STANDARD") + " m"),
                        new MetricItem("Healthy Adult Range", "18.5 – 24.9")),
                formula,
                steps,
                "Disclaimer: BMI is a general screening measure for adults (20+ years) and is NOT a medical diagnosis; it does not distinguish muscle mass from body fat.",
                List.of("Adult BMI Range", "WHO Reference Category"),
                List.of(
                        List.of("Below 18.5", "Underweight"),
                        List.of("18.5 – 24.9", "Normal weight"),
                        List.of("25.0 – 29.9", "Overweight"),
                        List.of("30.0 and above", "Obesity")),
                null);
    }

    private BigDecimal resolveHeightInMeters(CalculatorRequest request) {
        if ("FT_IN".equalsIgnoreCase(request.getHeightUnit())) {
            BigDecimal feet = ConversionUtils.requireNonNegative(
                    ConversionUtils.parseDecimal(request.getHeightPrimary(), "Height (feet)"), "Height (feet)");
            String inchesRaw = (request.getHeightInches() == null || request.getHeightInches().trim().isEmpty())
                    ? "0"
                    : request.getHeightInches();
            BigDecimal inches = ConversionUtils.requireNonNegative(
                    ConversionUtils.parseDecimal(inchesRaw, "Height (inches)"), "Height (inches)");
            if (inches.compareTo(TWELVE) >= 0) {
                throw new InvalidConversionException("Inches must be less than 12.");
            }
            BigDecimal totalInches = feet.multiply(TWELVE, ConversionUtils.PRECISION).add(inches);
            ConversionUtils.requirePositive(totalInches, "Total height");
            BigDecimal meters = totalInches.multiply(METERS_PER_INCH, ConversionUtils.PRECISION);
            validateHeightBounds(meters);
            return meters;
        }

        BigDecimal cm = ConversionUtils.requirePositive(
                ConversionUtils.parseDecimal(request.getHeightPrimary(), "Height (cm)"), "Height (cm)");
        BigDecimal meters = cm.divide(HUNDRED, ConversionUtils.PRECISION);
        validateHeightBounds(meters);
        return meters;
    }

    private void validateHeightBounds(BigDecimal meters) {
        if (meters.compareTo(new BigDecimal("0.3")) < 0 || meters.compareTo(new BigDecimal("3.0")) > 0) {
            throw new InvalidConversionException("Please enter a realistic human height (0.3 m to 3.0 m).");
        }
    }

    private BigDecimal resolveWeightInKg(CalculatorRequest request) {
        BigDecimal value = ConversionUtils.requirePositive(
                ConversionUtils.parseDecimal(request.getWeightValue(), "Weight"), "Weight");
        BigDecimal kg = "LB".equalsIgnoreCase(request.getWeightUnit())
                ? value.multiply(KG_PER_POUND, ConversionUtils.PRECISION)
                : value;
        if (kg.compareTo(new BigDecimal("1")) < 0 || kg.compareTo(new BigDecimal("700")) > 0) {
            throw new InvalidConversionException("Please enter a realistic weight (1 kg to 700 kg).");
        }
        return kg;
    }

    private String classifyAdultBmi(BigDecimal bmi) {
        if (bmi.compareTo(new BigDecimal("18.5")) < 0) {
            return "Underweight";
        }
        if (bmi.compareTo(new BigDecimal("25.0")) < 0) {
            return "Normal weight";
        }
        if (bmi.compareTo(new BigDecimal("30.0")) < 0) {
            return "Overweight";
        }
        if (bmi.compareTo(new BigDecimal("35.0")) < 0) {
            return "Obesity (Class I)";
        }
        if (bmi.compareTo(new BigDecimal("40.0")) < 0) {
            return "Obesity (Class II)";
        }
        return "Obesity (Class III)";
    }
}
