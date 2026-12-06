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
 * Handles Energy and Power conversions (Category M).
 */
@Service
public class EnergyConversionService {

    private static final Map<String, BigDecimal> TO_JOULES = Map.of(
            "J", BigDecimal.ONE,
            "kJ", new BigDecimal("1000"),
            "cal", new BigDecimal("4.184"),
            "kcal", new BigDecimal("4184"),
            "kWh", new BigDecimal("3600000"),
            "BTU", new BigDecimal("1055.05585262"),
            "eV", new BigDecimal("1.602176634E-19")
    );

    private static final Map<String, BigDecimal> TO_WATTS = Map.of(
            "W", BigDecimal.ONE,
            "kW", new BigDecimal("1000"),
            "hp", new BigDecimal("745.6998715822702")
    );

    private static final List<UnitOption> UNITS = List.of(
            new UnitOption("J", "Joule (J)"),
            new UnitOption("kJ", "Kilojoule (kJ)"),
            new UnitOption("cal", "Calorie (cal)"),
            new UnitOption("kcal", "Kilocalorie (kcal)"),
            new UnitOption("kWh", "Kilowatt-hour (kWh)"),
            new UnitOption("BTU", "British Thermal Unit (BTU)"),
            new UnitOption("eV", "Electronvolt (eV)"),
            new UnitOption("W", "Watt (W)"),
            new UnitOption("kW", "Kilowatt (kW)"),
            new UnitOption("hp", "Horsepower (hp)")
    );

    public List<UnitOption> getUnits() {
        return UNITS;
    }

    public UniversalConversionResult convert(ConversionRequest request) {
        String source = ConversionUtils.requireNonBlank(request.getSourceUnit(), "Source unit");
        String target = ConversionUtils.requireNonBlank(request.getTargetUnit(), "Target unit");
        BigDecimal input = ConversionUtils.requireNonNegative(
                ConversionUtils.parseDecimal(request.getValue(), "Energy/Power value"),
                "Energy/Power value");

        boolean sourceEnergy = TO_JOULES.containsKey(source);
        boolean targetEnergy = TO_JOULES.containsKey(target);
        boolean sourcePower = TO_WATTS.containsKey(source);
        boolean targetPower = TO_WATTS.containsKey(target);

        if (sourceEnergy && targetEnergy) {
            return ConversionUtils.buildLinearResult(
                    ConversionCategory.ENERGY_POWER.getDisplayName(),
                    request,
                    input,
                    source,
                    target,
                    TO_JOULES.get(source),
                    TO_JOULES.get(target),
                    "Energy conversion (1 cal = 4.184 J, 1 kWh = 3.6×10⁶ J, 1 eV = 1.602176634×10⁻¹⁹ J).");
        }

        if (sourcePower && targetPower) {
            return ConversionUtils.buildLinearResult(
                    ConversionCategory.ENERGY_POWER.getDisplayName(),
                    request,
                    input,
                    source,
                    target,
                    TO_WATTS.get(source),
                    TO_WATTS.get(target),
                    "Power conversion (1 mechanical hp ≈ 745.70 W).");
        }

        throw new InvalidConversionException(
                "Cannot mix Energy units (J, kJ, cal, kcal, kWh, BTU, eV) with Power units (W, kW, hp).");
    }
}
