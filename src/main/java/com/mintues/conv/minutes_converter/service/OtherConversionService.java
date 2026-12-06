package com.mintues.conv.minutes_converter.service;

import com.mintues.conv.minutes_converter.enums.ConversionCategory;
import com.mintues.conv.minutes_converter.exception.InvalidConversionException;
import com.mintues.conv.minutes_converter.model.ConversionRequest;
import com.mintues.conv.minutes_converter.model.UnitOption;
import com.mintues.conv.minutes_converter.model.UniversalConversionResult;
import java.math.BigDecimal;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import org.springframework.stereotype.Service;

/**
 * Handles Other Useful Conversions (Category P):
 * Frequency, Electrical (Current, Voltage, Resistance), Magnetic Field, Density, Torque,
 * Cooking Measurements, Paper Sizes, Shoe Sizes, and Clothing Sizes.
 */
@Service
public class OtherConversionService {

    private static final Map<String, String> UNIT_GROUP = Map.ofEntries(
            Map.entry("Hz", "FREQ"), Map.entry("kHz", "FREQ"), Map.entry("MHz", "FREQ"), Map.entry("GHz", "FREQ"),
            Map.entry("A", "CURR"), Map.entry("mA", "CURR"),
            Map.entry("V", "VOLT"), Map.entry("mV", "VOLT"), Map.entry("kV", "VOLT"),
            Map.entry("Ohm", "RES"), Map.entry("kOhm", "RES"), Map.entry("MOhm", "RES"),
            Map.entry("T", "MAG"), Map.entry("G", "MAG"),
            Map.entry("kgm3", "DENS"), Map.entry("gcm3", "DENS"),
            Map.entry("Nm", "TORQ"), Map.entry("lbft", "TORQ"),
            Map.entry("cup", "COOK"), Map.entry("tbsp", "COOK"), Map.entry("tsp", "COOK"), Map.entry("ml", "COOK")
    );

    private static final Map<String, BigDecimal> TO_BASE = Map.ofEntries(
            // Frequency -> Hz
            Map.entry("Hz", BigDecimal.ONE),
            Map.entry("kHz", new BigDecimal("1000")),
            Map.entry("MHz", new BigDecimal("1000000")),
            Map.entry("GHz", new BigDecimal("1000000000")),
            // Current -> A
            Map.entry("A", BigDecimal.ONE),
            Map.entry("mA", new BigDecimal("0.001")),
            // Voltage -> V
            Map.entry("V", BigDecimal.ONE),
            Map.entry("mV", new BigDecimal("0.001")),
            Map.entry("kV", new BigDecimal("1000")),
            // Resistance -> Ohm
            Map.entry("Ohm", BigDecimal.ONE),
            Map.entry("kOhm", new BigDecimal("1000")),
            Map.entry("MOhm", new BigDecimal("1000000")),
            // Magnetic Field -> Tesla
            Map.entry("T", BigDecimal.ONE),
            Map.entry("G", new BigDecimal("0.0001")),
            // Density -> kg/m³
            Map.entry("kgm3", BigDecimal.ONE),
            Map.entry("gcm3", new BigDecimal("1000")),
            // Torque -> Nm
            Map.entry("Nm", BigDecimal.ONE),
            Map.entry("lbft", new BigDecimal("1.3558179483314004")),
            // Cooking -> mL
            Map.entry("ml", BigDecimal.ONE),
            Map.entry("tsp", new BigDecimal("4.92892159375")),
            Map.entry("tbsp", new BigDecimal("14.78676478125")),
            Map.entry("cup", new BigDecimal("236.5882365"))
    );

    private static final List<UnitOption> UNITS = List.of(
            new UnitOption("Hz", "Frequency: Hertz (Hz)"),
            new UnitOption("kHz", "Frequency: Kilohertz (kHz)"),
            new UnitOption("MHz", "Frequency: Megahertz (MHz)"),
            new UnitOption("GHz", "Frequency: Gigahertz (GHz)"),
            new UnitOption("A", "Current: Ampere (A)"),
            new UnitOption("mA", "Current: Milliampere (mA)"),
            new UnitOption("V", "Voltage: Volt (V)"),
            new UnitOption("mV", "Voltage: Millivolt (mV)"),
            new UnitOption("kV", "Voltage: Kilovolt (kV)"),
            new UnitOption("Ohm", "Resistance: Ohm (Ω)"),
            new UnitOption("kOhm", "Resistance: Kiloohm (kΩ)"),
            new UnitOption("MOhm", "Resistance: Megaohm (MΩ)"),
            new UnitOption("T", "Magnetic Field: Tesla (T)"),
            new UnitOption("G", "Magnetic Field: Gauss (G)"),
            new UnitOption("kgm3", "Density: kg/m³"),
            new UnitOption("gcm3", "Density: g/cm³"),
            new UnitOption("Nm", "Torque: Newton-meter (Nm)"),
            new UnitOption("lbft", "Torque: Pound-foot (lb-ft)"),
            new UnitOption("cup", "Cooking: US Cup"),
            new UnitOption("tbsp", "Cooking: US Tablespoon"),
            new UnitOption("tsp", "Cooking: US Teaspoon"),
            new UnitOption("ml", "Cooking: Milliliter (mL)"),
            new UnitOption("SHOE_IN", "Shoe Size: India"),
            new UnitOption("SHOE_UK", "Shoe Size: UK"),
            new UnitOption("SHOE_US", "Shoe Size: US (Men's)"),
            new UnitOption("SHOE_EU", "Shoe Size: EU"),
            new UnitOption("CLOTH_INTL", "Clothing Size: S / M / L / XL"),
            new UnitOption("CLOTH_US", "Clothing Size: US Chest (36–44)"),
            new UnitOption("CLOTH_EU", "Clothing Size: EU Chest (46–54)"),
            new UnitOption("PAPER_ISO", "Paper Size Lookup (A3, A4, A5)")
    );

    public List<UnitOption> getUnits() {
        return UNITS;
    }

    public UniversalConversionResult convert(ConversionRequest request) {
        String source = ConversionUtils.requireNonBlank(request.getSourceUnit(), "Source unit");
        String target = ConversionUtils.requireNonBlank(request.getTargetUnit(), "Target unit");

        if ("PAPER_ISO".equals(source) || "PAPER_ISO".equals(target)) {
            return lookupPaperSize(request.getValue());
        }
        if (source.startsWith("SHOE_") && target.startsWith("SHOE_")) {
            return convertShoeSize(request.getValue(), source, target);
        }
        if (source.startsWith("CLOTH_") && target.startsWith("CLOTH_")) {
            return convertClothingSize(request.getValue(), source, target);
        }

        String sourceGroup = UNIT_GROUP.get(source);
        String targetGroup = UNIT_GROUP.get(target);
        if (sourceGroup == null || !sourceGroup.equals(targetGroup)) {
            throw new InvalidConversionException(
                    "Please select compatible units from the same category (e.g. Hz↔MHz, A↔mA, V↔kV, Shoe↔Shoe).");
        }

        BigDecimal input = ConversionUtils.requireNonNegative(
                ConversionUtils.parseDecimal(request.getValue(), "Value"), "Value");

        return ConversionUtils.buildLinearResult(
                ConversionCategory.OTHER.getDisplayName(),
                request,
                input,
                source,
                target,
                TO_BASE.get(source),
                TO_BASE.get(target),
                "Exact physical/SI or US cooking conversion.");
    }

    private UniversalConversionResult convertShoeSize(String raw, String source, String target) {
        BigDecimal size = ConversionUtils.requirePositive(
                ConversionUtils.parseDecimal(raw, "Shoe size"), "Shoe size");

        // Normalize to UK/India men's base (Assumption: India == UK, US Men's = UK + 1, EU ≈ UK + 33)
        BigDecimal ukBase = switch (source) {
            case "SHOE_IN", "SHOE_UK" -> size;
            case "SHOE_US" -> size.subtract(BigDecimal.ONE);
            case "SHOE_EU" -> size.subtract(new BigDecimal("33"));
            default -> throw new InvalidConversionException("Unsupported shoe size system.");
        };

        BigDecimal converted = switch (target) {
            case "SHOE_IN", "SHOE_UK" -> ukBase;
            case "SHOE_US" -> ukBase.add(BigDecimal.ONE);
            case "SHOE_EU" -> ukBase.add(new BigDecimal("33"));
            default -> throw new InvalidConversionException("Unsupported shoe size system.");
        };

        return new UniversalConversionResult(
                ConversionCategory.OTHER.getDisplayName(),
                raw,
                source,
                target,
                ConversionUtils.formatDecimal(converted) + " (" + target.replace("SHOE_", "") + ")",
                "Assumption: Standard adult men's chart (IN ≈ UK, US ≈ UK + 1, EU ≈ UK + 33). Actual fit varies by brand and women's/kids' sizing.");
    }

    private UniversalConversionResult convertClothingSize(String raw, String source, String target) {
        String normalized = ConversionUtils.requireNonBlank(raw, "Clothing size").toUpperCase(Locale.ROOT);
        List<String> intl = List.of("XS", "S", "M", "L", "XL", "XXL");
        List<String> us = List.of("34", "36", "38", "40", "42", "44");
        List<String> eu = List.of("44", "46", "48", "50", "52", "54");

        int index = switch (source) {
            case "CLOTH_INTL" -> intl.indexOf(normalized);
            case "CLOTH_US" -> us.indexOf(normalized);
            case "CLOTH_EU" -> eu.indexOf(normalized);
            default -> -1;
        };

        if (index < 0) {
            throw new InvalidConversionException(
                    "Supported clothing sizes: XS, S, M, L, XL, XXL (Intl) | 34–44 (US) | 44–54 (EU).");
        }

        String result = switch (target) {
            case "CLOTH_INTL" -> intl.get(index);
            case "CLOTH_US" -> us.get(index);
            case "CLOTH_EU" -> eu.get(index);
            default -> throw new InvalidConversionException("Unsupported clothing size system.");
        };

        return new UniversalConversionResult(
                ConversionCategory.OTHER.getDisplayName(),
                normalized,
                source,
                target,
                result,
                "Assumption: General men's chest-size equivalence (S=36 US/46 EU, M=38/48, L=40/50, XL=42/52). Fit varies by manufacturer.");
    }

    private UniversalConversionResult lookupPaperSize(String raw) {
        String code = ConversionUtils.requireNonBlank(raw, "Paper size (A3, A4, A5)").toUpperCase(Locale.ROOT);
        String dimensions = switch (code) {
            case "A3" -> "297 × 420 mm (11.69 × 16.54 in)";
            case "A4" -> "210 × 297 mm (8.27 × 11.69 in)";
            case "A5" -> "148 × 210 mm (5.83 × 8.27 in)";
            default -> throw new InvalidConversionException("Enter A3, A4, or A5.");
        };
        return new UniversalConversionResult(
                ConversionCategory.OTHER.getDisplayName(),
                code,
                "ISO",
                "Dimensions",
                dimensions,
                "ISO 216 standard paper dimensions.");
    }
}
