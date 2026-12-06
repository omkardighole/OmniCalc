package com.mintues.conv.minutes_converter.service;

import com.mintues.conv.minutes_converter.enums.ConversionCategory;
import com.mintues.conv.minutes_converter.exception.InvalidConversionException;
import com.mintues.conv.minutes_converter.model.ConversionRequest;
import com.mintues.conv.minutes_converter.model.UnitOption;
import com.mintues.conv.minutes_converter.model.UniversalConversionResult;
import java.math.BigDecimal;
import java.util.List;
import java.util.Locale;
import org.springframework.stereotype.Service;

/**
 * Handles Data & Computer Science conversions (Category J):
 * Character/ASCII/Unicode, BCD, Angles (Degrees/Radians/Gradians), and Colors (RGB/HEX/HSL).
 */
@Service
public class DataCsService {

    private static final BigDecimal PI = new BigDecimal("3.14159265358979323846");
    private static final BigDecimal ONE_EIGHTY = new BigDecimal("180");
    private static final BigDecimal TWO_HUNDRED = new BigDecimal("200");

    private static final List<UnitOption> UNITS = List.of(
            new UnitOption("CHAR", "Character (e.g. A)"),
            new UnitOption("ASCII_CODE", "ASCII Decimal Value (0–127)"),
            new UnitOption("UNICODE", "Unicode Code Point (U+XXXX)"),
            new UnitOption("DEC_BCD", "Decimal Integer (for BCD)"),
            new UnitOption("BCD", "BCD (4-bit per digit)"),
            new UnitOption("DEG", "Degrees (°)"),
            new UnitOption("RAD", "Radians (rad)"),
            new UnitOption("GRAD", "Gradians (grad)"),
            new UnitOption("RGB", "RGB Color (e.g. 255, 87, 51)"),
            new UnitOption("HEX_COLOR", "HEX Color (e.g. #FF5733)"),
            new UnitOption("HSL", "HSL Color (e.g. 11, 100%, 60%)")
    );

    public List<UnitOption> getUnits() {
        return UNITS;
    }

    public UniversalConversionResult convert(ConversionRequest request) {
        String source = ConversionUtils.requireNonBlank(request.getSourceUnit(), "Source unit");
        String target = ConversionUtils.requireNonBlank(request.getTargetUnit(), "Target unit");
        String raw = ConversionUtils.requireNonBlank(request.getValue(), "Input value");

        if (isAngle(source) && isAngle(target)) {
            return convertAngle(request, raw, source, target);
        }
        if (isColor(source) && isColor(target)) {
            return convertColor(raw, source, target);
        }
        if (("DEC_BCD".equals(source) && "BCD".equals(target))
                || ("BCD".equals(source) && "DEC_BCD".equals(target))) {
            return convertBcd(raw, source, target);
        }
        if (isCharEncoding(source) && isCharEncoding(target)) {
            return convertCharEncoding(raw, source, target);
        }

        throw new InvalidConversionException(
                "Incompatible Data/CS units: convert within Angles (DEG/RAD/GRAD), Colors (RGB/HEX/HSL), BCD, or Character/ASCII/Unicode.");
    }

    private boolean isAngle(String unit) {
        return "DEG".equals(unit) || "RAD".equals(unit) || "GRAD".equals(unit);
    }

    private boolean isColor(String unit) {
        return "RGB".equals(unit) || "HEX_COLOR".equals(unit) || "HSL".equals(unit);
    }

    private boolean isCharEncoding(String unit) {
        return "CHAR".equals(unit) || "ASCII_CODE".equals(unit) || "UNICODE".equals(unit);
    }

    private UniversalConversionResult convertAngle(
            ConversionRequest request, String raw, String source, String target) {
        BigDecimal value = ConversionUtils.parseDecimal(raw, "Angle");
        BigDecimal radians = switch (source) {
            case "RAD" -> value;
            case "DEG" -> value.multiply(PI, ConversionUtils.PRECISION).divide(ONE_EIGHTY, ConversionUtils.PRECISION);
            case "GRAD" -> value.multiply(PI, ConversionUtils.PRECISION).divide(TWO_HUNDRED, ConversionUtils.PRECISION);
            default -> throw new InvalidConversionException("Unsupported angle unit.");
        };

        BigDecimal result = switch (target) {
            case "RAD" -> radians;
            case "DEG" -> radians.multiply(ONE_EIGHTY, ConversionUtils.PRECISION).divide(PI, ConversionUtils.PRECISION);
            case "GRAD" -> radians.multiply(TWO_HUNDRED, ConversionUtils.PRECISION).divide(PI, ConversionUtils.PRECISION);
            default -> throw new InvalidConversionException("Unsupported angle unit.");
        };

        String formatted = ConversionUtils.formatWithRequest(result, request);
        return new UniversalConversionResult(
                ConversionCategory.DATA_CS.getDisplayName(),
                raw,
                source,
                target,
                formatted + " " + target,
                "180° = π rad = 200 grad.",
                "180° = π rad = 200 grad",
                "Via radians",
                raw + " " + source + " = " + formatted + " " + target);
    }

    private UniversalConversionResult convertBcd(String raw, String source, String target) {
        if ("DEC_BCD".equals(source)) {
            if (!raw.matches("^\\d+$")) {
                throw new InvalidConversionException("Decimal for BCD must contain only digits 0-9.");
            }
            StringBuilder bcd = new StringBuilder();
            for (int i = 0; i < raw.length(); i++) {
                int digit = raw.charAt(i) - '0';
                String nibble = String.format("%4s", Integer.toBinaryString(digit)).replace(' ', '0');
                if (i > 0) {
                    bcd.append(' ');
                }
                bcd.append(nibble);
            }
            return new UniversalConversionResult(
                    ConversionCategory.DATA_CS.getDisplayName(), raw, source, target, bcd.toString(),
                    "Each decimal digit is encoded into 4 binary bits (8421 BCD).");
        } else {
            String compact = raw.replaceAll("\\s+", "");
            if (!compact.matches("^[01]+$") || compact.length() % 4 != 0) {
                throw new InvalidConversionException("BCD input must consist of 4-bit binary groups (e.g. 0100 0010).");
            }
            StringBuilder decimal = new StringBuilder();
            for (int i = 0; i < compact.length(); i += 4) {
                int digit = Integer.parseInt(compact.substring(i, i + 4), 2);
                if (digit > 9) {
                    throw new InvalidConversionException("Invalid BCD nibble '" + compact.substring(i, i + 4) + "' (> 9).");
                }
                decimal.append(digit);
            }
            return new UniversalConversionResult(
                    ConversionCategory.DATA_CS.getDisplayName(), raw, source, target, decimal.toString(),
                    "Decoded from 4-bit 8421 BCD nibbles.");
        }
    }

    private UniversalConversionResult convertCharEncoding(String raw, String source, String target) {
        int codePoint = switch (source) {
            case "CHAR" -> {
                if (raw.codePointCount(0, raw.length()) != 1) {
                    throw new InvalidConversionException("Enter a single character.");
                }
                yield raw.codePointAt(0);
            }
            case "ASCII_CODE" -> {
                int code = parseIntInRange(raw, 0, 127, "ASCII code");
                yield code;
            }
            case "UNICODE" -> {
                String hex = raw.toUpperCase(Locale.ROOT).replaceFirst("^U\\+", "").replaceFirst("^0X", "");
                try {
                    int cp = Integer.parseInt(hex, 16);
                    if (!Character.isValidCodePoint(cp)) {
                        throw new InvalidConversionException("Invalid Unicode code point.");
                    }
                    yield cp;
                } catch (NumberFormatException ex) {
                    throw new InvalidConversionException("Enter Unicode like U+0041 or 0041.");
                }
            }
            default -> throw new InvalidConversionException("Unsupported encoding unit.");
        };

        String formatted = switch (target) {
            case "CHAR" -> new String(Character.toChars(codePoint));
            case "ASCII_CODE" -> {
                if (codePoint > 127) {
                    throw new InvalidConversionException("Character is outside 7-bit ASCII range (0–127).");
                }
                yield String.valueOf(codePoint);
            }
            case "UNICODE" -> String.format("U+%04X", codePoint);
            default -> throw new InvalidConversionException("Unsupported target encoding unit.");
        };

        return new UniversalConversionResult(
                ConversionCategory.DATA_CS.getDisplayName(),
                raw,
                source,
                target,
                formatted,
                "Character: '" + new String(Character.toChars(codePoint)) + "'");
    }

    private UniversalConversionResult convertColor(String raw, String source, String target) {
        int[] rgb = switch (source) {
            case "RGB" -> parseRgb(raw);
            case "HEX_COLOR" -> parseHexColor(raw);
            case "HSL" -> parseHslToRgb(raw);
            default -> throw new InvalidConversionException("Unsupported color format.");
        };

        String formatted = switch (target) {
            case "RGB" -> String.format("rgb(%d, %d, %d)", rgb[0], rgb[1], rgb[2]);
            case "HEX_COLOR" -> String.format("#%02X%02X%02X", rgb[0], rgb[1], rgb[2]);
            case "HSL" -> rgbToHslString(rgb[0], rgb[1], rgb[2]);
            default -> throw new InvalidConversionException("Unsupported target color format.");
        };

        return new UniversalConversionResult(
                ConversionCategory.DATA_CS.getDisplayName(),
                raw,
                source,
                target,
                formatted,
                "Converted via sRGB color space.");
    }

    private int[] parseRgb(String raw) {
        String cleaned = raw.replaceAll("(?i)rgb|\\(|\\)", "").trim();
        String[] parts = cleaned.split("[,\\s]+");
        if (parts.length != 3) {
            throw new InvalidConversionException("Enter RGB as three values 0–255 (e.g. 255, 87, 51).");
        }
        return new int[]{
                parseIntInRange(parts[0], 0, 255, "Red"),
                parseIntInRange(parts[1], 0, 255, "Green"),
                parseIntInRange(parts[2], 0, 255, "Blue")
        };
    }

    private int[] parseHexColor(String raw) {
        String hex = raw.trim().replaceFirst("^#", "");
        if (hex.length() == 3) {
            hex = "" + hex.charAt(0) + hex.charAt(0)
                    + hex.charAt(1) + hex.charAt(1)
                    + hex.charAt(2) + hex.charAt(2);
        }
        if (!hex.matches("^[0-9a-fA-F]{6}$")) {
            throw new InvalidConversionException("Enter HEX color like #FF5733 or #F53.");
        }
        return new int[]{
                Integer.parseInt(hex.substring(0, 2), 16),
                Integer.parseInt(hex.substring(2, 4), 16),
                Integer.parseInt(hex.substring(4, 6), 16)
        };
    }

    private int[] parseHslToRgb(String raw) {
        String cleaned = raw.replaceAll("(?i)hsl|\\(|\\)|%", "").trim();
        String[] parts = cleaned.split("[,\\s]+");
        if (parts.length != 3) {
            throw new InvalidConversionException("Enter HSL as 'H, S%, L%' (e.g. 11, 100%, 60%).");
        }
        double h = parseDoubleInRange(parts[0], 0, 360, "Hue") / 360.0;
        double s = parseDoubleInRange(parts[1], 0, 100, "Saturation") / 100.0;
        double l = parseDoubleInRange(parts[2], 0, 100, "Lightness") / 100.0;

        if (s == 0) {
            int gray = (int) Math.round(l * 255);
            return new int[]{gray, gray, gray};
        }
        double q = l < 0.5 ? l * (1 + s) : l + s - l * s;
        double p = 2 * l - q;
        return new int[]{
                (int) Math.round(hueToRgb(p, q, h + 1.0 / 3.0) * 255),
                (int) Math.round(hueToRgb(p, q, h) * 255),
                (int) Math.round(hueToRgb(p, q, h - 1.0 / 3.0) * 255)
        };
    }

    private double hueToRgb(double p, double q, double t) {
        double wrapped = t;
        if (wrapped < 0) wrapped += 1;
        if (wrapped > 1) wrapped -= 1;
        if (wrapped < 1.0 / 6.0) return p + (q - p) * 6 * wrapped;
        if (wrapped < 1.0 / 2.0) return q;
        if (wrapped < 2.0 / 3.0) return p + (q - p) * (2.0 / 3.0 - wrapped) * 6;
        return p;
    }

    private String rgbToHslString(int rInt, int gInt, int bInt) {
        double r = rInt / 255.0;
        double g = gInt / 255.0;
        double b = bInt / 255.0;
        double max = Math.max(r, Math.max(g, b));
        double min = Math.min(r, Math.min(g, b));
        double h = 0;
        double s;
        double l = (max + min) / 2.0;

        if (max == min) {
            s = 0;
        } else {
            double d = max - min;
            s = l > 0.5 ? d / (2.0 - max - min) : d / (max + min);
            if (max == r) {
                h = (g - b) / d + (g < b ? 6 : 0);
            } else if (max == g) {
                h = (b - r) / d + 2;
            } else {
                h = (r - g) / d + 4;
            }
            h /= 6.0;
        }
        return String.format("hsl(%d, %d%%, %d%%)",
                Math.round(h * 360), Math.round(s * 100), Math.round(l * 100));
    }

    private int parseIntInRange(String raw, int min, int max, String label) {
        try {
            int val = Integer.parseInt(raw.trim());
            if (val < min || val > max) {
                throw new InvalidConversionException(label + " must be between " + min + " and " + max + ".");
            }
            return val;
        } catch (NumberFormatException ex) {
            throw new InvalidConversionException(label + " must be a whole number.");
        }
    }

    private double parseDoubleInRange(String raw, double min, double max, String label) {
        try {
            double val = Double.parseDouble(raw.trim());
            if (val < min || val > max) {
                throw new InvalidConversionException(label + " must be between " + min + " and " + max + ".");
            }
            return val;
        } catch (NumberFormatException ex) {
            throw new InvalidConversionException(label + " must be a valid number.");
        }
    }
}
