package com.mintues.conv.minutes_converter.service;

import com.mintues.conv.minutes_converter.enums.ConversionCategory;
import com.mintues.conv.minutes_converter.exception.InvalidConversionException;
import com.mintues.conv.minutes_converter.model.ConversionRequest;
import com.mintues.conv.minutes_converter.model.UnitOption;
import com.mintues.conv.minutes_converter.model.UniversalConversionResult;
import java.math.BigDecimal;
import java.math.BigInteger;
import java.math.RoundingMode;
import java.util.List;
import org.springframework.stereotype.Service;

/**
 * Handles Mathematics conversions (Category L):
 * Fractions, Decimals, Percentages, Ratios, Degrees/Radians, Scientific Notation, and Binary Fractions.
 */
@Service
public class MathematicsService {

    private static final BigDecimal PI = new BigDecimal("3.14159265358979323846");
    private static final BigDecimal ONE_EIGHTY = new BigDecimal("180");
    private static final BigDecimal HUNDRED = new BigDecimal("100");

    private static final List<UnitOption> UNITS = List.of(
            new UnitOption("FRAC", "Fraction (e.g. 3/4)"),
            new UnitOption("DEC", "Decimal (e.g. 0.75)"),
            new UnitOption("PCT", "Percentage (e.g. 75)"),
            new UnitOption("RATIO", "Ratio (e.g. 3:4)"),
            new UnitOption("DEG", "Degrees (°)"),
            new UnitOption("RAD", "Radians (rad)"),
            new UnitOption("SCI", "Scientific Notation (e.g. 1.25E+6)"),
            new UnitOption("BIN_FRAC", "Binary Fraction (e.g. 101.101)")
    );

    public List<UnitOption> getUnits() {
        return UNITS;
    }

    public UniversalConversionResult convert(ConversionRequest request) {
        String source = ConversionUtils.requireNonBlank(request.getSourceUnit(), "Source format");
        String target = ConversionUtils.requireNonBlank(request.getTargetUnit(), "Target format");
        String raw = ConversionUtils.requireNonBlank(request.getValue(), "Input value");

        if (("DEG".equals(source) && "RAD".equals(target)) || ("RAD".equals(source) && "DEG".equals(target))) {
            return convertAngle(raw, source, target);
        }

        if ("BIN_FRAC".equals(source) && "DEC".equals(target)) {
            return binaryFractionToDecimal(raw);
        }

        if ("RATIO".equals(source) && "PCT".equals(target)) {
            return ratioToPercentage(raw);
        }

        BigDecimal decimal = switch (source) {
            case "FRAC" -> parseFraction(raw);
            case "DEC", "SCI" -> ConversionUtils.parseDecimal(raw, "Number");
            case "PCT" -> ConversionUtils.parseDecimal(raw.replace("%", "").trim(), "Percentage")
                    .divide(HUNDRED, ConversionUtils.PRECISION);
            case "RATIO" -> parseRatio(raw);
            default -> throw new InvalidConversionException(
                    "Unsupported source/target combination: " + source + " → " + target + ".");
        };

        String formatted = switch (target) {
            case "DEC" -> ConversionUtils.formatWithRequest(decimal, request);
            case "PCT" -> ConversionUtils.formatWithRequest(
                    decimal.multiply(HUNDRED, ConversionUtils.PRECISION), request) + "%";
            case "FRAC" -> toReducedFraction(decimal);
            case "SCI" -> ConversionUtils.formatWithSettings(
                    decimal, request.getPrecision(), request.getRoundingMode(), "SCIENTIFIC");
            case "RATIO" -> toReducedFraction(decimal).replace("/", ":");
            default -> throw new InvalidConversionException(
                    "Unsupported target format '" + target + "' for source '" + source + "'.");
        };

        return new UniversalConversionResult(
                ConversionCategory.MATHEMATICS.getDisplayName(),
                raw,
                source,
                target,
                formatted,
                "Exact BigDecimal calculation.",
                source + " -> " + target,
                "Base value: " + ConversionUtils.formatDecimal(decimal),
                raw + " = " + formatted);
    }

    private UniversalConversionResult convertAngle(String raw, String source, String target) {
        BigDecimal value = ConversionUtils.parseDecimal(raw, "Angle");
        BigDecimal result = "DEG".equals(source)
                ? value.multiply(PI, ConversionUtils.PRECISION).divide(ONE_EIGHTY, ConversionUtils.PRECISION)
                : value.multiply(ONE_EIGHTY, ConversionUtils.PRECISION).divide(PI, ConversionUtils.PRECISION);
        return new UniversalConversionResult(
                ConversionCategory.MATHEMATICS.getDisplayName(),
                raw,
                source,
                target,
                ConversionUtils.formatDecimal(result) + " " + target,
                "180° = π radians.");
    }

    private UniversalConversionResult ratioToPercentage(String raw) {
        String[] parts = raw.split(":");
        if (parts.length != 2) {
            throw new InvalidConversionException("Enter ratio in 'a:b' format (e.g. 3:4).");
        }
        BigDecimal a = ConversionUtils.parseDecimal(parts[0], "First ratio term");
        BigDecimal b = ConversionUtils.parseDecimal(parts[1], "Second ratio term");
        if (b.compareTo(BigDecimal.ZERO) == 0) {
            throw new InvalidConversionException("Cannot divide by zero in ratio.");
        }
        BigDecimal pctOfB = a.divide(b, ConversionUtils.PRECISION).multiply(HUNDRED, ConversionUtils.PRECISION);
        BigDecimal sum = a.add(b);
        String note = sum.compareTo(BigDecimal.ZERO) != 0
                ? String.format("As part of total (%s:%s): %s%% vs %s%%",
                        ConversionUtils.formatDecimal(a),
                        ConversionUtils.formatDecimal(b),
                        ConversionUtils.formatDecimal(a.divide(sum, ConversionUtils.PRECISION).multiply(HUNDRED)),
                        ConversionUtils.formatDecimal(b.divide(sum, ConversionUtils.PRECISION).multiply(HUNDRED)))
                : "Ratio percentage a / b × 100.";

        return new UniversalConversionResult(
                ConversionCategory.MATHEMATICS.getDisplayName(),
                raw,
                "RATIO",
                "PCT",
                ConversionUtils.formatDecimal(pctOfB) + "%",
                note);
    }

    private UniversalConversionResult binaryFractionToDecimal(String raw) {
        String trimmed = raw.trim();
        boolean negative = trimmed.startsWith("-");
        if (negative) {
            trimmed = trimmed.substring(1);
        }
        if (!trimmed.matches("^[01]+(\\.[01]+)?$")) {
            throw new InvalidConversionException("Enter a valid binary fraction (e.g. 101.101).");
        }

        String[] parts = trimmed.split("\\.");
        BigDecimal total = new BigDecimal(new BigInteger(parts[0], 2));
        if (parts.length == 2) {
            String frac = parts[1];
            BigDecimal weight = BigDecimal.ONE;
            BigDecimal two = new BigDecimal("2");
            for (int i = 0; i < frac.length(); i++) {
                weight = weight.divide(two, ConversionUtils.PRECISION);
                if (frac.charAt(i) == '1') {
                    total = total.add(weight);
                }
            }
        }
        if (negative) {
            total = total.negate();
        }
        return new UniversalConversionResult(
                ConversionCategory.MATHEMATICS.getDisplayName(),
                raw,
                "BIN_FRAC",
                "DEC",
                ConversionUtils.formatDecimal(total),
                "Each fractional bit represents 2⁻¹, 2⁻², 2⁻³, ...");
    }

    private BigDecimal parseFraction(String raw) {
        String[] parts = raw.split("/");
        if (parts.length != 2) {
            throw new InvalidConversionException("Enter fraction in 'numerator/denominator' format (e.g. 3/4).");
        }
        BigDecimal numerator = ConversionUtils.parseDecimal(parts[0], "Numerator");
        BigDecimal denominator = ConversionUtils.parseDecimal(parts[1], "Denominator");
        if (denominator.compareTo(BigDecimal.ZERO) == 0) {
            throw new InvalidConversionException("Denominator cannot be zero.");
        }
        return numerator.divide(denominator, ConversionUtils.PRECISION);
    }

    private BigDecimal parseRatio(String raw) {
        String[] parts = raw.split(":");
        if (parts.length != 2) {
            throw new InvalidConversionException("Enter ratio in 'a:b' format (e.g. 3:4).");
        }
        BigDecimal a = ConversionUtils.parseDecimal(parts[0], "First ratio term");
        BigDecimal b = ConversionUtils.parseDecimal(parts[1], "Second ratio term");
        if (b.compareTo(BigDecimal.ZERO) == 0) {
            throw new InvalidConversionException("Second ratio term cannot be zero.");
        }
        return a.divide(b, ConversionUtils.PRECISION);
    }

    private String toReducedFraction(BigDecimal value) {
        BigDecimal normalized = value.stripTrailingZeros();
        int scale = Math.max(normalized.scale(), 0);
        if (scale > 12) {
            normalized = normalized.setScale(12, RoundingMode.HALF_UP).stripTrailingZeros();
            scale = Math.max(normalized.scale(), 0);
        }
        BigInteger numerator = normalized.movePointRight(scale).toBigIntegerExact();
        BigInteger denominator = BigInteger.TEN.pow(scale);
        BigInteger gcd = numerator.gcd(denominator);
        return numerator.divide(gcd) + "/" + denominator.divide(gcd);
    }
}
