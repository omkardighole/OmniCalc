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
 * Handles Pressure conversions (Category N) using Pascal (Pa) as the base unit.
 */
@Service
public class PressureConversionService {

    private static final Map<String, BigDecimal> TO_PASCAL = Map.of(
            "Pa", BigDecimal.ONE,
            "kPa", new BigDecimal("1000"),
            "bar", new BigDecimal("100000"),
            "psi", new BigDecimal("6894.757293168361"),
            "atm", new BigDecimal("101325"),
            "mmHg", new BigDecimal("133.322387415")
    );

    private static final List<UnitOption> UNITS = List.of(
            new UnitOption("Pa", "Pascal (Pa)"),
            new UnitOption("kPa", "Kilopascal (kPa)"),
            new UnitOption("bar", "Bar (bar)"),
            new UnitOption("psi", "Pounds per sq inch (PSI)"),
            new UnitOption("atm", "Standard Atmosphere (atm)"),
            new UnitOption("mmHg", "Millimeter of Mercury (mmHg)")
    );

    public List<UnitOption> getUnits() {
        return UNITS;
    }

    public UniversalConversionResult convert(ConversionRequest request) {
        String source = ConversionUtils.requireNonBlank(request.getSourceUnit(), "Source unit");
        String target = ConversionUtils.requireNonBlank(request.getTargetUnit(), "Target unit");

        BigDecimal sourceFactor = TO_PASCAL.get(source);
        BigDecimal targetFactor = TO_PASCAL.get(target);
        if (sourceFactor == null || targetFactor == null) {
            throw new InvalidConversionException("Unsupported pressure unit.");
        }

        BigDecimal input = ConversionUtils.requireNonNegative(
                ConversionUtils.parseDecimal(request.getValue(), "Pressure value"),
                "Pressure value");

        return ConversionUtils.buildLinearResult(
                ConversionCategory.PRESSURE.getDisplayName(),
                request,
                input,
                source,
                target,
                sourceFactor,
                targetFactor,
                "1 atm = 101,325 Pa; 1 bar = 100,000 Pa; 1 mmHg = 133.322 Pa.");
    }
}
