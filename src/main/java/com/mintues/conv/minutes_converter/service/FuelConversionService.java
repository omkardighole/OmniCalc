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
 * Handles Fuel & Consumption conversions (Category O), including fuel economy (with US vs UK MPG),
 * Liters / US Gallons / UK Gallons, Fuel Cost, and Distance/Efficiency calculations.
 */
@Service
public class FuelConversionService {

    private static final BigDecimal LITERS_PER_US_GALLON = new BigDecimal("3.785411784");
    private static final BigDecimal LITERS_PER_UK_GALLON = new BigDecimal("4.54609");
    private static final BigDecimal KM_PER_MILE = new BigDecimal("1.609344");
    private static final BigDecimal US_GAL_TO_UK_GAL = new BigDecimal("1.2009499255");
    private static final BigDecimal HUNDRED = new BigDecimal("100");

    private static final Map<String, BigDecimal> VOLUME_TO_LITERS = Map.of(
            "L", BigDecimal.ONE,
            "GAL_US", LITERS_PER_US_GALLON,
            "GAL_UK", LITERS_PER_UK_GALLON
    );

    private static final List<UnitOption> UNITS = List.of(
            new UnitOption("KML", "Kilometers per Liter (km/L)"),
            new UnitOption("L100KM", "Liters per 100 km (L/100 km)"),
            new UnitOption("US_MPG", "US Miles per Gallon (US MPG)"),
            new UnitOption("UK_MPG", "UK Miles per Gallon (UK MPG)"),
            new UnitOption("L", "Liters (L)"),
            new UnitOption("GAL_US", "US Gallons (3.785 L)"),
            new UnitOption("GAL_UK", "UK Imperial Gallons (4.546 L)"),
            new UnitOption("FUEL_COST", "Fuel Cost Calculator (Liters × Price/L)"),
            new UnitOption("DIST_EFF", "Distance & Fuel Efficiency (Distance km ÷ Fuel L)")
    );

    public List<UnitOption> getUnits() {
        return UNITS;
    }

    public UniversalConversionResult convert(ConversionRequest request) {
        String source = ConversionUtils.requireNonBlank(request.getSourceUnit(), "Source unit");
        String target = ConversionUtils.requireNonBlank(request.getTargetUnit(), "Target unit");

        if ("FUEL_COST".equals(source) || "FUEL_COST".equals(target)) {
            return calculateFuelCost(request);
        }
        if ("DIST_EFF".equals(source) || "DIST_EFF".equals(target)) {
            return calculateDistanceEfficiency(request);
        }

        if (VOLUME_TO_LITERS.containsKey(source) && VOLUME_TO_LITERS.containsKey(target)) {
            BigDecimal input = ConversionUtils.requireNonNegative(
                    ConversionUtils.parseDecimal(request.getValue(), "Volume"), "Volume");
            return ConversionUtils.buildLinearResult(
                    ConversionCategory.FUEL.getDisplayName(),
                    request,
                    input,
                    source,
                    target,
                    VOLUME_TO_LITERS.get(source),
                    VOLUME_TO_LITERS.get(target),
                    "Regional difference: 1 US Gallon = 3.7854 L; 1 UK Imperial Gallon = 4.5461 L.");
        }

        if (isEconomy(source) && isEconomy(target)) {
            BigDecimal input = ConversionUtils.requirePositive(
                    ConversionUtils.parseDecimal(request.getValue(), "Fuel economy"),
                    "Fuel economy");
            BigDecimal kml = toKmPerLiter(input, source);
            BigDecimal result = fromKmPerLiter(kml, target);
            String formatted = ConversionUtils.formatWithRequest(result, request);

            String formula = ("L100KM".equals(source) || "L100KM".equals(target))
                    ? "L/100 km = 100 ÷ km/L"
                    : "Convert via km/L using regional gallon size";
            String steps = String.format("%s %s -> %s km/L -> %s %s",
                    input.stripTrailingZeros().toPlainString(),
                    source,
                    ConversionUtils.formatWithRequest(kml, request),
                    formatted,
                    target);

            return new UniversalConversionResult(
                    ConversionCategory.FUEL.getDisplayName(),
                    input.toPlainString(),
                    source,
                    target,
                    formatted + " " + target,
                    "Regional difference: US MPG uses 3.7854 L/gal; UK MPG uses 4.5461 L/gal (1 UK MPG ≈ 0.8327 US MPG).",
                    formula,
                    "Via km/L",
                    steps);
        }

        throw new InvalidConversionException("Select compatible Fuel Economy units, Volume units, or a Calculator mode.");
    }

    private boolean isEconomy(String unit) {
        return "KML".equals(unit) || "L100KM".equals(unit) || "US_MPG".equals(unit) || "UK_MPG".equals(unit);
    }

    private BigDecimal toKmPerLiter(BigDecimal value, String unit) {
        return switch (unit) {
            case "KML" -> value;
            case "L100KM" -> HUNDRED.divide(value, ConversionUtils.PRECISION);
            case "US_MPG" -> value.multiply(KM_PER_MILE, ConversionUtils.PRECISION)
                    .divide(LITERS_PER_US_GALLON, ConversionUtils.PRECISION);
            case "UK_MPG" -> value.divide(US_GAL_TO_UK_GAL, ConversionUtils.PRECISION)
                    .multiply(KM_PER_MILE, ConversionUtils.PRECISION)
                    .divide(LITERS_PER_US_GALLON, ConversionUtils.PRECISION);
            default -> throw new InvalidConversionException("Unsupported fuel economy unit.");
        };
    }

    private BigDecimal fromKmPerLiter(BigDecimal kml, String unit) {
        return switch (unit) {
            case "KML" -> kml;
            case "L100KM" -> HUNDRED.divide(kml, ConversionUtils.PRECISION);
            case "US_MPG" -> kml.multiply(LITERS_PER_US_GALLON, ConversionUtils.PRECISION)
                    .divide(KM_PER_MILE, ConversionUtils.PRECISION);
            case "UK_MPG" -> kml.multiply(LITERS_PER_US_GALLON, ConversionUtils.PRECISION)
                    .divide(KM_PER_MILE, ConversionUtils.PRECISION)
                    .multiply(US_GAL_TO_UK_GAL, ConversionUtils.PRECISION);
            default -> throw new InvalidConversionException("Unsupported fuel economy unit.");
        };
    }

    private UniversalConversionResult calculateFuelCost(ConversionRequest request) {
        BigDecimal liters = ConversionUtils.requireNonNegative(
                ConversionUtils.parseDecimal(request.getValue(), "Fuel (Liters)"), "Fuel (Liters)");
        BigDecimal price = ConversionUtils.requireNonNegative(
                ConversionUtils.parseDecimal(request.getSecondaryValue(), "Price per Liter"), "Price per Liter");
        BigDecimal totalCost = liters.multiply(price, ConversionUtils.PRECISION);
        String formattedCost = ConversionUtils.formatWithSettings(
                totalCost,
                "AUTO".equalsIgnoreCase(request.getPrecision()) ? "2" : request.getPrecision(),
                request.getRoundingMode(),
                request.getNotation());

        return new UniversalConversionResult(
                ConversionCategory.FUEL.getDisplayName(),
                liters.toPlainString() + " L × " + price.toPlainString(),
                "Liters",
                "Cost",
                formattedCost,
                "Total Fuel Cost = Fuel Used (L) × Price per Liter.",
                "Cost = Liters × Price/L",
                price.toPlainString() + " per L",
                liters.toPlainString() + " × " + price.toPlainString() + " = " + formattedCost);
    }

    private UniversalConversionResult calculateDistanceEfficiency(ConversionRequest request) {
        BigDecimal distanceKm = ConversionUtils.requireNonNegative(
                ConversionUtils.parseDecimal(request.getValue(), "Distance (km)"), "Distance (km)");
        BigDecimal fuelLiters = ConversionUtils.requirePositive(
                ConversionUtils.parseDecimal(request.getSecondaryValue(), "Fuel used (L)"), "Fuel used (L)");
        BigDecimal kml = distanceKm.divide(fuelLiters, ConversionUtils.PRECISION);
        BigDecimal l100 = distanceKm.compareTo(BigDecimal.ZERO) > 0
                ? HUNDRED.divide(kml, ConversionUtils.PRECISION)
                : BigDecimal.ZERO;

        String fmtKml = ConversionUtils.formatWithRequest(kml, request);
        String fmtL100 = ConversionUtils.formatWithRequest(l100, request);

        return new UniversalConversionResult(
                ConversionCategory.FUEL.getDisplayName(),
                distanceKm.toPlainString() + " km / " + fuelLiters.toPlainString() + " L",
                "km",
                "Efficiency",
                fmtKml + " km/L (" + fmtL100 + " L/100 km)",
                "Calculated as Distance (km) ÷ Fuel Used (L).",
                "Efficiency = Distance ÷ Fuel",
                "100 ÷ km/L for L/100 km",
                distanceKm.toPlainString() + " ÷ " + fuelLiters.toPlainString() + " = " + fmtKml + " km/L");
    }
}
