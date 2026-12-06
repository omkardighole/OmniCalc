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
 * Handles Speed conversions (Category G) using meters per second (m/s) as the base unit.
 */
@Service
public class SpeedConversionService {

    private static final Map<String, BigDecimal> TO_MPS = Map.of(
            "mps", BigDecimal.ONE,
            "kmh", new BigDecimal("0.2777777777777778"),
            "mph", new BigDecimal("0.44704"),
            "knot", new BigDecimal("0.5144444444444445"),
            "mach", new BigDecimal("343")
    );

    private static final List<UnitOption> UNITS = List.of(
            new UnitOption("kmh", "Kilometers per hour (km/h)"),
            new UnitOption("mps", "Meters per second (m/s)"),
            new UnitOption("mph", "Miles per hour (mph)"),
            new UnitOption("knot", "Knot (kn)"),
            new UnitOption("mach", "Mach (approx. sea level)")
    );

    public List<UnitOption> getUnits() {
        return UNITS;
    }

    public UniversalConversionResult convert(ConversionRequest request) {
        String source = ConversionUtils.requireNonBlank(request.getSourceUnit(), "Source unit");
        String target = ConversionUtils.requireNonBlank(request.getTargetUnit(), "Target unit");

        BigDecimal sourceFactor = TO_MPS.get(source);
        BigDecimal targetFactor = TO_MPS.get(target);
        if (sourceFactor == null || targetFactor == null) {
            throw new InvalidConversionException("Unsupported speed unit.");
        }

        BigDecimal input = ConversionUtils.requireNonNegative(
                ConversionUtils.parseDecimal(request.getValue(), "Speed value"),
                "Speed value");

        String note = ("mach".equals(source) || "mach".equals(target))
                ? "Environmental assumption: 1 Mach ≈ 343 m/s (1,234.8 km/h) in dry air at 20 °C at sea level; speed of sound drops at higher altitude / lower temperature."
                : "1 Knot = 1.852 km/h (1 nautical mile/hour).";

        return ConversionUtils.buildLinearResult(
                ConversionCategory.SPEED.getDisplayName(),
                request,
                input,
                source,
                target,
                sourceFactor,
                targetFactor,
                note);
    }
}
