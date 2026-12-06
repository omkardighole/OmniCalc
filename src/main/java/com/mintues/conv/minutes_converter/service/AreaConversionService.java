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
 * Handles Area conversions (Category E) using square meters as the base unit.
 */
@Service
public class AreaConversionService {

    private static final Map<String, BigDecimal> TO_SQM = Map.ofEntries(
            Map.entry("sqm", BigDecimal.ONE),
            Map.entry("sqft", new BigDecimal("0.09290304")),
            Map.entry("sqkm", new BigDecimal("1000000")),
            Map.entry("sqmi", new BigDecimal("2589988.110336")),
            Map.entry("acre", new BigDecimal("4046.8564224")),
            Map.entry("ha", new BigDecimal("10000")),
            Map.entry("guntha", new BigDecimal("101.17141056")), // 1089 sq ft (1/40 acre)
            Map.entry("sqyd", new BigDecimal("0.83612736")),
            Map.entry("sqin", new BigDecimal("0.00064516")),
            Map.entry("bigha", new BigDecimal("2529.285264")),   // Standard Pucca Bigha = 0.625 acre
            Map.entry("are", new BigDecimal("100"))
    );

    private static final List<UnitOption> UNITS = List.of(
            new UnitOption("sqm", "Square Meter (m²)"),
            new UnitOption("sqft", "Square Feet (sq ft)"),
            new UnitOption("sqkm", "Square Kilometer (km²)"),
            new UnitOption("sqmi", "Square Mile (sq mi)"),
            new UnitOption("acre", "Acre"),
            new UnitOption("ha", "Hectare (ha)"),
            new UnitOption("guntha", "Guntha (1,089 sq ft)"),
            new UnitOption("sqyd", "Square Yard (sq yd)"),
            new UnitOption("sqin", "Square Inch (sq in)"),
            new UnitOption("bigha", "Bigha (Pucca / 0.625 Acre)"),
            new UnitOption("are", "Are / R (100 m²)")
    );

    public List<UnitOption> getUnits() {
        return UNITS;
    }

    public UniversalConversionResult convert(ConversionRequest request) {
        String source = ConversionUtils.requireNonBlank(request.getSourceUnit(), "Source unit");
        String target = ConversionUtils.requireNonBlank(request.getTargetUnit(), "Target unit");

        BigDecimal sourceFactor = TO_SQM.get(source);
        BigDecimal targetFactor = TO_SQM.get(target);
        if (sourceFactor == null || targetFactor == null) {
            throw new InvalidConversionException("Unsupported area unit.");
        }

        BigDecimal input = ConversionUtils.requireNonNegative(
                ConversionUtils.parseDecimal(request.getValue(), "Area value"),
                "Area value");

        String note = ("bigha".equals(source) || "bigha".equals(target) || "guntha".equals(source) || "guntha".equals(target))
                ? "Regional assumption: Land units vary by Indian state. Using standard Pucca Bigha = 0.625 acres (2,529.29 m²) and Guntha = 1,089 sq ft (101.17 m²)."
                : "1 Hectare = 10,000 m²; 1 Are = 100 m²; 1 Acre = 43,560 sq ft.";

        return ConversionUtils.buildLinearResult(
                ConversionCategory.AREA.getDisplayName(),
                request,
                input,
                source,
                target,
                sourceFactor,
                targetFactor,
                note);
    }
}
