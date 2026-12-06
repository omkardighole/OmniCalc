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
 * Handles Length and Distance conversions (Category B) using meters as the base unit.
 */
@Service
public class LengthConversionService {

    private static final Map<String, BigDecimal> TO_METERS = Map.ofEntries(
            Map.entry("nm", new BigDecimal("0.000000001")),
            Map.entry("um", new BigDecimal("0.000001")),
            Map.entry("mm", new BigDecimal("0.001")),
            Map.entry("cm", new BigDecimal("0.01")),
            Map.entry("m", BigDecimal.ONE),
            Map.entry("km", new BigDecimal("1000")),
            Map.entry("in", new BigDecimal("0.0254")),
            Map.entry("ft", new BigDecimal("0.3048")),
            Map.entry("yd", new BigDecimal("0.9144")),
            Map.entry("mi", new BigDecimal("1609.344")),
            Map.entry("nmi", new BigDecimal("1852"))
    );

    private static final List<UnitOption> UNITS = List.of(
            new UnitOption("nm", "Nanometer (nm)"),
            new UnitOption("um", "Micrometer (µm)"),
            new UnitOption("mm", "Millimeter (mm)"),
            new UnitOption("cm", "Centimeter (cm)"),
            new UnitOption("m", "Meter (m)"),
            new UnitOption("km", "Kilometer (km)"),
            new UnitOption("in", "Inch (in)"),
            new UnitOption("ft", "Feet (ft)"),
            new UnitOption("yd", "Yard (yd)"),
            new UnitOption("mi", "Mile (mi)"),
            new UnitOption("nmi", "Nautical Mile (nmi)")
    );

    public List<UnitOption> getUnits() {
        return UNITS;
    }

    public UniversalConversionResult convert(ConversionRequest request) {
        String source = ConversionUtils.requireNonBlank(request.getSourceUnit(), "Source unit");
        String target = ConversionUtils.requireNonBlank(request.getTargetUnit(), "Target unit");

        BigDecimal sourceFactor = TO_METERS.get(source);
        BigDecimal targetFactor = TO_METERS.get(target);
        if (sourceFactor == null || targetFactor == null) {
            throw new InvalidConversionException("Unsupported length unit.");
        }

        BigDecimal input = ConversionUtils.requireNonNegative(
                ConversionUtils.parseDecimal(request.getValue(), "Length value"),
                "Length value");
        return ConversionUtils.buildLinearResult(
                ConversionCategory.LENGTH.getDisplayName(),
                request,
                input,
                source,
                target,
                sourceFactor,
                targetFactor,
                "Exact international metric/imperial factors (1 inch = 2.54 cm, 1 mile = 1,609.344 m).");
    }
}
