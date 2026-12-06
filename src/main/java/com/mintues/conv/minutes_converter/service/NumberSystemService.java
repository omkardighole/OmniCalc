package com.mintues.conv.minutes_converter.service;

import com.mintues.conv.minutes_converter.enums.ConversionCategory;
import com.mintues.conv.minutes_converter.exception.InvalidConversionException;
import com.mintues.conv.minutes_converter.model.ConversionRequest;
import com.mintues.conv.minutes_converter.model.UnitOption;
import com.mintues.conv.minutes_converter.model.UniversalConversionResult;
import java.math.BigInteger;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Locale;
import java.util.stream.Collectors;
import org.springframework.stereotype.Service;

/**
 * Handles Number System conversions (Category I): Decimal, Binary, Octal, Hexadecimal,
 * Roman Numerals, and ASCII representations.
 */
@Service
public class NumberSystemService {

    private static final int[] ROMAN_VALUES = {1000, 900, 500, 400, 100, 90, 50, 40, 10, 9, 5, 4, 1};
    private static final String[] ROMAN_SYMBOLS = {"M", "CM", "D", "CD", "C", "XC", "L", "XL", "X", "IX", "V", "IV", "I"};

    private static final List<UnitOption> UNITS = List.of(
            new UnitOption("DEC", "Decimal (Base 10)"),
            new UnitOption("BIN", "Binary (Base 2)"),
            new UnitOption("OCT", "Octal (Base 8)"),
            new UnitOption("HEX", "Hexadecimal (Base 16)"),
            new UnitOption("ROMAN", "Roman Numerals (1–3999)"),
            new UnitOption("ASCII", "ASCII Text")
    );

    public List<UnitOption> getUnits() {
        return UNITS;
    }

    public UniversalConversionResult convert(ConversionRequest request) {
        String source = ConversionUtils.requireNonBlank(request.getSourceUnit(), "Source format");
        String target = ConversionUtils.requireNonBlank(request.getTargetUnit(), "Target format");
        String raw = ConversionUtils.requireNonBlank(request.getValue(), "Input value");

        if ("ASCII".equals(target) && !"ASCII".equals(source)) {
            return codesToAscii(raw, source);
        }
        if ("ASCII".equals(source) && !"ASCII".equals(target)) {
            return asciiToCodes(raw, target);
        }
        if ("ASCII".equals(source) && "ASCII".equals(target)) {
            return new UniversalConversionResult(
                    ConversionCategory.NUMBER_SYSTEM.getDisplayName(), raw, source, target, raw, "Identity conversion.");
        }

        BigInteger number = parseToBigInteger(raw, source);
        String formatted = formatFromBigInteger(number, target);

        return new UniversalConversionResult(
                ConversionCategory.NUMBER_SYSTEM.getDisplayName(),
                raw,
                source,
                target,
                formatted,
                "Converted via arbitrary-precision integer arithmetic.");
    }

    private BigInteger parseToBigInteger(String raw, String format) {
        try {
            return switch (format) {
                case "DEC" -> new BigInteger(raw, 10);
                case "BIN" -> new BigInteger(raw.replaceAll("\\s+", ""), 2);
                case "OCT" -> new BigInteger(raw.replaceAll("\\s+", ""), 8);
                case "HEX" -> new BigInteger(raw.replaceAll("\\s+", "").replaceFirst("^0[xX]", ""), 16);
                case "ROMAN" -> BigInteger.valueOf(romanToInt(raw.toUpperCase(Locale.ROOT)));
                default -> throw new InvalidConversionException("Unsupported number format: " + format);
            };
        } catch (NumberFormatException ex) {
            throw new InvalidConversionException("Invalid " + format + " value: '" + raw + "'.");
        }
    }

    private String formatFromBigInteger(BigInteger number, String format) {
        return switch (format) {
            case "DEC" -> number.toString(10);
            case "BIN" -> number.toString(2);
            case "OCT" -> number.toString(8);
            case "HEX" -> number.toString(16).toUpperCase(Locale.ROOT);
            case "ROMAN" -> intToRoman(number);
            default -> throw new InvalidConversionException("Unsupported target format: " + format);
        };
    }

    private UniversalConversionResult asciiToCodes(String text, String targetFormat) {
        int radix = switch (targetFormat) {
            case "DEC" -> 10;
            case "BIN" -> 2;
            case "OCT" -> 8;
            case "HEX" -> 16;
            default -> throw new InvalidConversionException("ASCII text can be converted to DEC, BIN, OCT, or HEX.");
        };

        byte[] bytes = text.getBytes(StandardCharsets.US_ASCII);
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < bytes.length; i++) {
            int code = bytes[i] & 0xFF;
            String token = Integer.toString(code, radix).toUpperCase(Locale.ROOT);
            if ("BIN".equals(targetFormat)) {
                token = String.format("%8s", token).replace(' ', '0');
            }
            if (i > 0) {
                sb.append(' ');
            }
            sb.append(token);
        }

        return new UniversalConversionResult(
                ConversionCategory.NUMBER_SYSTEM.getDisplayName(),
                text,
                "ASCII",
                targetFormat,
                sb.toString(),
                "Each character is encoded as its space-separated ASCII code.");
    }

    private UniversalConversionResult codesToAscii(String rawCodes, String sourceFormat) {
        int radix = switch (sourceFormat) {
            case "DEC" -> 10;
            case "BIN" -> 2;
            case "OCT" -> 8;
            case "HEX" -> 16;
            default -> throw new InvalidConversionException("Only DEC, BIN, OCT, or HEX codes can be converted to ASCII.");
        };

        String[] tokens = rawCodes.split("[\\s,]+");
        StringBuilder ascii = new StringBuilder();
        for (String token : tokens) {
            if (token.isEmpty()) {
                continue;
            }
            int code;
            try {
                code = Integer.parseInt(token.replaceFirst("^0[xX]", ""), radix);
            } catch (NumberFormatException ex) {
                throw new InvalidConversionException("Invalid " + sourceFormat + " byte token: '" + token + "'.");
            }
            if (code < 0 || code > 127) {
                throw new InvalidConversionException("ASCII code must be between 0 and 127 (got " + code + ").");
            }
            ascii.append((char) code);
        }

        return new UniversalConversionResult(
                ConversionCategory.NUMBER_SYSTEM.getDisplayName(),
                rawCodes,
                sourceFormat,
                "ASCII",
                ascii.toString(),
                "Separate multiple character codes with spaces (e.g. 72 105).");
    }

    private String intToRoman(BigInteger value) {
        if (value.compareTo(BigInteger.ONE) < 0 || value.compareTo(BigInteger.valueOf(3999)) > 0) {
            throw new InvalidConversionException("Roman numerals only support integers from 1 to 3999.");
        }
        int remaining = value.intValue();
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < ROMAN_VALUES.length; i++) {
            while (remaining >= ROMAN_VALUES[i]) {
                sb.append(ROMAN_SYMBOLS[i]);
                remaining -= ROMAN_VALUES[i];
            }
        }
        return sb.toString();
    }

    private int romanToInt(String roman) {
        if (!roman.matches("^[IVXLCDM]+$")) {
            throw new InvalidConversionException("Invalid Roman numeral characters in '" + roman + "'.");
        }
        int total = 0;
        int prev = 0;
        for (int i = roman.length() - 1; i >= 0; i--) {
            int curr = switch (roman.charAt(i)) {
                case 'I' -> 1;
                case 'V' -> 5;
                case 'X' -> 10;
                case 'L' -> 50;
                case 'C' -> 100;
                case 'D' -> 500;
                case 'M' -> 1000;
                default -> 0;
            };
            total = curr < prev ? total - curr : total + curr;
            prev = curr;
        }
        if (total < 1 || total > 3999 || !intToRoman(BigInteger.valueOf(total)).equals(roman)) {
            throw new InvalidConversionException("Invalid Roman numeral format: '" + roman + "'.");
        }
        return total;
    }
}
