package com.mintues.conv.minutes_converter.service;

import com.mintues.conv.minutes_converter.enums.ConversionCategory;
import com.mintues.conv.minutes_converter.exception.InvalidConversionException;
import com.mintues.conv.minutes_converter.model.ConversionRequest;
import com.mintues.conv.minutes_converter.model.UnitOption;
import com.mintues.conv.minutes_converter.model.UniversalConversionResult;
import java.math.BigDecimal;
import java.util.List;
import java.util.Map;
import org.springframework.stereotype.Service;

/**
 * Handles Volume conversions (Category F) using milliliters as the base unit,
 * supporting both US Gallon and UK Imperial Gallon.
 */
@Service
public class VolumeConversionService {

    private static final Map<String, BigDecimal> TO_ML = Map.ofEntries(
            Map.entry("ml", BigDecimal.ONE),
            Map.entry("cc", BigDecimal.ONE),
            Map.entry("l", new BigDecimal("1000")),
            Map.entry("kl", new BigDecimal("1000000")),
            Map.entry("gal", new BigDecimal("3785.411784")),
            Map.entry("ukgal", new BigDecimal("4546.09")),
            Map.entry("cup", new BigDecimal("236.5882365")),
            Map.entry("tbsp", new BigDecimal("14.78676478125")),
            Map.entry("tsp", new BigDecimal("4.92892159375")),
            Map.entry("m3", new BigDecimal("1000000")),
            Map.entry("ft3", new BigDecimal("28316.846592"))
    );

    private static final List<UnitOption> UNITS = List.of(
            new UnitOption("ml", "Milliliter (mL)"),
            new UnitOption("cc", "Cubic Centimeter (cm³ / cc)"),
            new UnitOption("l", "Liter (L)"),
            new UnitOption("kl", "Kiloliter (kL)"),
            new UnitOption("gal", "US Gallon (3.785 L)"),
            new UnitOption("ukgal", "UK Imperial Gallon (4.546 L)"),
            new UnitOption("cup", "US Cup (236.59 mL)"),
            new UnitOption("tbsp", "US Tablespoon (tbsp)"),
            new UnitOption("tsp", "US Teaspoon (tsp)"),
            new UnitOption("m3", "Cubic Meter (m³)"),
            new UnitOption("ft3", "Cubic Feet (ft³)")
    );

    public List<UnitOption> getUnits() {
        return UNITS;
    }

    public UniversalConversionResult convert(ConversionRequest request) {
        String source = ConversionUtils.requireNonBlank(request.getSourceUnit(), "Source unit");
        String target = ConversionUtils.requireNonBlank(request.getTargetUnit(), "Target unit");

        BigDecimal sourceFactor = TO_ML.get(source);
        BigDecimal targetFactor = TO_ML.get(target);
        if (sourceFactor == null || targetFactor == null) {
            throw new InvalidConversionException("Unsupported volume unit.");
        }

        BigDecimal input = ConversionUtils.requireNonNegative(
                ConversionUtils.parseDecimal(request.getValue(), "Volume value"),
                "Volume value");

        return ConversionUtils.buildLinearResult(
                ConversionCategory.VOLUME.getDisplayName(),
                request,
                input,
                source,
                target,
                sourceFactor,
                targetFactor,
                "Regional difference: 1 US Liquid Gallon = 3.7854 L; 1 UK Imperial Gallon = 4.5461 L. Cup/tbsp/tsp use US customary sizes.");
    }
}
