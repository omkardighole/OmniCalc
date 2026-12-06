package com.mintues.conv.minutes_converter.service;

import com.mintues.conv.minutes_converter.enums.RoundingModeOption;
import com.mintues.conv.minutes_converter.exception.InvalidConversionException;
import com.mintues.conv.minutes_converter.model.ConversionRequest;
import com.mintues.conv.minutes_converter.model.UniversalConversionResult;
import java.math.BigDecimal;
import java.math.MathContext;
import java.math.RoundingMode;
import java.text.DecimalFormat;
import java.text.DecimalFormatSymbols;
import java.time.LocalDate;
import java.time.format.DateTimeParseException;
import java.util.Locale;

/**
 * Shared validation, BigDecimal parsing, precision/rounding/notation formatting,
 * and ratio-conversion helpers used across services and calculators.
 */
public final class ConversionUtils {

    public static final MathContext PRECISION = MathContext.DECIMAL128;
    private static final BigDecimal SCIENTIFIC_UPPER = new BigDecimal("1E12");
    private static final BigDecimal SCIENTIFIC_LOWER = new BigDecimal("1E-6");
    private static final int MAX_EXPONENT_MAGNITUDE = 500;

    private ConversionUtils() {
    }

    public static String requireNonBlank(String raw, String fieldName) {
        if (raw == null || raw.trim().isEmpty()) {
            throw new InvalidConversionException(fieldName + " is required.");
        }
        return raw.trim();
    }

    public static BigDecimal parseDecimal(String raw, String fieldName) {
        String trimmed = requireNonBlank(raw, fieldName);
        try {
            BigDecimal value = new BigDecimal(trimmed);
            validateMagnitude(value, fieldName);
            return value;
        } catch (NumberFormatException ex) {
            throw new InvalidConversionException(fieldName + " must be a valid number.");
        }
    }

    public static int parseIntInRange(String raw, int min, int max, String fieldName) {
        String trimmed = requireNonBlank(raw, fieldName);
        try {
            int val = Integer.parseInt(trimmed);
            if (val < min || val > max) {
                throw new InvalidConversionException(fieldName + " must be between " + min + " and " + max + ".");
            }
            return val;
        } catch (NumberFormatException ex) {
            throw new InvalidConversionException(fieldName + " must be a valid whole number.");
        }
    }

    public static LocalDate parseDate(String raw, String fieldName) {
        String trimmed = requireNonBlank(raw, fieldName);
        try {
            return LocalDate.parse(trimmed);
        } catch (DateTimeParseException ex) {
            throw new InvalidConversionException(fieldName + " must be a valid date (YYYY-MM-DD).");
        }
    }

    public static void validateMagnitude(BigDecimal value, String fieldName) {
        if (value.compareTo(BigDecimal.ZERO) == 0) {
            return;
        }
        int exponent = value.precision() - value.scale() - 1;
        if (Math.abs(exponent) > MAX_EXPONENT_MAGNITUDE) {
            throw new InvalidConversionException(
                    fieldName + " exceeds safe numerical limits (±10^" + MAX_EXPONENT_MAGNITUDE + ").");
        }
    }

    public static BigDecimal requireNonNegative(BigDecimal value, String fieldName) {
        if (value.compareTo(BigDecimal.ZERO) < 0) {
            throw new InvalidConversionException(fieldName + " cannot be negative.");
        }
        return value;
    }

    public static BigDecimal requirePositive(BigDecimal value, String fieldName) {
        if (value.compareTo(BigDecimal.ZERO) <= 0) {
            throw new InvalidConversionException(fieldName + " must be greater than zero.");
        }
        return value;
    }

    public static BigDecimal convertByFactor(
            BigDecimal value,
            BigDecimal sourceToBase,
            BigDecimal targetToBase) {
        BigDecimal inBase = value.multiply(sourceToBase, PRECISION);
        return inBase.divide(targetToBase, PRECISION);
    }

    public static String formatDecimal(BigDecimal value) {
        return formatWithSettings(value, "AUTO", "HALF_UP", "STANDARD");
    }

    public static String formatWithSettings(
            BigDecimal value,
            String precisionSetting,
            String roundingSetting,
            String notationSetting) {
        if (value == null) {
            return "0";
        }
        validateMagnitude(value, "Result");

        RoundingMode roundingMode = RoundingModeOption.fromCode(roundingSetting).getRoundingMode();
        Integer fixedScale = parseScaleOrNull(precisionSetting);
        boolean forceScientific = "SCIENTIFIC".equalsIgnoreCase(notationSetting);

        if (value.compareTo(BigDecimal.ZERO) == 0) {
            if (forceScientific) {
                return "0E0";
            }
            return fixedScale != null
                    ? BigDecimal.ZERO.setScale(fixedScale, roundingMode).toPlainString()
                    : "0";
        }

        BigDecimal abs = value.abs();
        boolean autoScientific = fixedScale == null
                && (abs.compareTo(SCIENTIFIC_UPPER) >= 0 || abs.compareTo(SCIENTIFIC_LOWER) < 0);

        if (forceScientific || autoScientific) {
            return formatScientific(value, fixedScale != null ? fixedScale : 6, roundingMode, fixedScale != null);
        }

        if (fixedScale != null) {
            BigDecimal scaled = value.setScale(fixedScale, roundingMode);
            if (scaled.compareTo(BigDecimal.ZERO) == 0) {
                return BigDecimal.ZERO.setScale(fixedScale, roundingMode).toPlainString();
            }
            return scaled.toPlainString();
        }

        BigDecimal auto = value.setScale(8, roundingMode).stripTrailingZeros();
        if (auto.compareTo(BigDecimal.ZERO) == 0) {
            return "0";
        }
        return auto.toPlainString();
    }

    public static String formatWithRequest(BigDecimal value, ConversionRequest request) {
        if (request == null) {
            return formatDecimal(value);
        }
        return formatWithSettings(value, request.getPrecision(), request.getRoundingMode(), request.getNotation());
    }

    public static BigDecimal roundFinancial(BigDecimal value, String precisionSetting, String roundingSetting) {
        RoundingMode mode = RoundingModeOption.fromCode(roundingSetting).getRoundingMode();
        Integer scale = parseScaleOrNull(precisionSetting);
        int targetScale = scale != null ? scale : 2;
        return value.setScale(targetScale, mode);
    }

    public static UniversalConversionResult buildLinearResult(
            String categoryName,
            ConversionRequest request,
            BigDecimal input,
            String sourceUnit,
            String targetUnit,
            BigDecimal sourceToBase,
            BigDecimal targetToBase,
            String note) {
        BigDecimal factor = sourceToBase.divide(targetToBase, PRECISION);
        BigDecimal rawResult = convertByFactor(input, sourceToBase, targetToBase);

        String formattedInput = input.stripTrailingZeros().toPlainString();
        String formattedFactor = formatWithSettings(factor, "AUTO", "HALF_UP", "STANDARD");
        String formattedNumber = formatWithRequest(rawResult, request);

        String formula = String.format("%s = %s × %s", targetUnit, sourceUnit, formattedFactor);
        String steps = String.format("%s × %s = %s %s", formattedInput, formattedFactor, formattedNumber, targetUnit);

        return new UniversalConversionResult(
                categoryName,
                formattedInput,
                sourceUnit,
                targetUnit,
                formattedNumber + " " + targetUnit,
                note,
                formula,
                formattedFactor,
                steps);
    }

    private static Integer parseScaleOrNull(String precisionSetting) {
        if (precisionSetting == null || precisionSetting.trim().isEmpty()
                || "AUTO".equalsIgnoreCase(precisionSetting.trim())) {
            return null;
        }
        return switch (precisionSetting.trim()) {
            case "2" -> 2;
            case "4" -> 4;
            case "6" -> 6;
            case "8" -> 8;
            case "10" -> 10;
            default -> throw new InvalidConversionException(
                    "Unsupported precision '" + precisionSetting + "'. Choose AUTO, 2, 4, 6, 8, or 10.");
        };
    }

    private static String formatScientific(
            BigDecimal value,
            int fractionDigits,
            RoundingMode roundingMode,
            boolean fixedFractionDigits) {
        String pattern = fixedFractionDigits
                ? "0." + "0".repeat(fractionDigits) + "E0"
                : "0." + "#".repeat(fractionDigits) + "E0";
        DecimalFormat df = new DecimalFormat(pattern, DecimalFormatSymbols.getInstance(Locale.ROOT));
        df.setRoundingMode(roundingMode);
        return df.format(value);
    }
}
