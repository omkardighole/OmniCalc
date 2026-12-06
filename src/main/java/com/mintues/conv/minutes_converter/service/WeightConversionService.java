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
 * Handles Weight and Mass conversions (Category C) using grams as the base unit,
 * distinguishing Metric Tonne, US Short Ton, and UK Long Ton.
 */
@Service
public class WeightConversionService {

    private static final Map<String, BigDecimal> TO_GRAMS = Map.ofEntries(
            Map.entry("ug", new BigDecimal("0.000001")),
            Map.entry("mg", new BigDecimal("0.001")),
            Map.entry("g", BigDecimal.ONE),
            Map.entry("kg", new BigDecimal("1000")),
            Map.entry("t", new BigDecimal("1000000")),
            Map.entry("uston", new BigDecimal("907184.74")),
            Map.entry("ukton", new BigDecimal("1016046.9088")),
            Map.entry("lb", new BigDecimal("453.59237")),
            Map.entry("oz", new BigDecimal("28.349523125")),
            Map.entry("st", new BigDecimal("6350.29318"))
    );

    private static final List<UnitOption> UNITS = List.of(
            new UnitOption("ug", "Microgram (µg)"),
            new UnitOption("mg", "Milligram (mg)"),
            new UnitOption("g", "Gram (g)"),
            new UnitOption("kg", "Kilogram (kg)"),
            new UnitOption("t", "Metric Tonne (t, 1,000 kg)"),
            new UnitOption("uston", "US Ton (short ton, 2,000 lb)"),
            new UnitOption("ukton", "UK Ton (long ton, 2,240 lb)"),
            new UnitOption("lb", "Pound (lb)"),
            new UnitOption("oz", "Ounce (oz)"),
            new UnitOption("st", "Stone (st)")
    );

    public List<UnitOption> getUnits() {
        return UNITS;
    }

    public UniversalConversionResult convert(ConversionRequest request) {
        String source = ConversionUtils.requireNonBlank(request.getSourceUnit(), "Source unit");
        String target = ConversionUtils.requireNonBlank(request.getTargetUnit(), "Target unit");

        BigDecimal sourceFactor = TO_GRAMS.get(source);
        BigDecimal targetFactor = TO_GRAMS.get(target);
        if (sourceFactor == null || targetFactor == null) {
            throw new InvalidConversionException("Unsupported weight unit.");
        }

        BigDecimal input = ConversionUtils.requireNonNegative(
                ConversionUtils.parseDecimal(request.getValue(), "Weight value"),
                "Weight value");

        return ConversionUtils.buildLinearResult(
                ConversionCategory.WEIGHT.getDisplayName(),
                request,
                input,
                source,
                target,
                sourceFactor,
                targetFactor,
                "Regional difference: 1 Metric Tonne = 1,000 kg; 1 US Short Ton = 2,000 lb (907.18 kg); 1 UK Long Ton = 2,240 lb (1,016.05 kg).");
    }
}
