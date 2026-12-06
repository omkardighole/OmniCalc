package com.mintues.conv.minutes_converter.service;

import com.mintues.conv.minutes_converter.enums.CalculatorType;
import com.mintues.conv.minutes_converter.exception.InvalidConversionException;
import com.mintues.conv.minutes_converter.model.CalculatorRequest;
import com.mintues.conv.minutes_converter.model.CalculatorRequest.ApplianceInput;
import com.mintues.conv.minutes_converter.model.CalculatorResult;
import com.mintues.conv.minutes_converter.model.CalculatorResult.MetricItem;
import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.List;
import org.springframework.stereotype.Service;

/**
 * Calculates single or multi-appliance electricity consumption (kWh) and estimated energy bill.
 */
@Service
public class ElectricityCalculatorService {

    private static final BigDecimal THOUSAND = new BigDecimal("1000");
    private static final BigDecimal TWENTY_FOUR = new BigDecimal("24");

    public CalculatorResult calculate(CalculatorRequest request) {
        int days = ConversionUtils.parseIntInRange(request.getBillingDays(), 1, 3660, "Number of days");
        BigDecimal tariff = ConversionUtils.requireNonNegative(
                ConversionUtils.parseDecimal(request.getTariffPerKwh(), "Electricity tariff per kWh"),
                "Electricity tariff per kWh");

        List<ApplianceInput> rowsInput = request.getAppliances();
        if (rowsInput == null || rowsInput.isEmpty()) {
            throw new InvalidConversionException("Add at least one appliance to calculate electricity consumption.");
        }

        List<List<String>> tableRows = new ArrayList<>();
        BigDecimal totalKwLoad = BigDecimal.ZERO;
        BigDecimal totalKwh = BigDecimal.ZERO;
        BigDecimal totalCost = BigDecimal.ZERO;
        int validCount = 0;

        for (int i = 0; i < rowsInput.size(); i++) {
            ApplianceInput item = rowsInput.get(i);
            boolean emptyName = item.getName() == null || item.getName().trim().isEmpty();
            boolean emptyPower = item.getPower() == null || item.getPower().trim().isEmpty();
            boolean emptyHours = item.getHoursPerDay() == null || item.getHoursPerDay().trim().isEmpty();
            if (emptyName && emptyPower && emptyHours) {
                continue;
            }

            validCount++;
            String name = emptyName ? "Appliance " + validCount : item.getName().trim();
            BigDecimal powerRaw = ConversionUtils.requirePositive(
                    ConversionUtils.parseDecimal(item.getPower(), name + " power"),
                    name + " power");
            BigDecimal hours = ConversionUtils.requireNonNegative(
                    ConversionUtils.parseDecimal(item.getHoursPerDay(), name + " daily hours"),
                    name + " daily hours");
            if (hours.compareTo(TWENTY_FOUR) > 0) {
                throw new InvalidConversionException(name + " daily usage cannot exceed 24 hours.");
            }

            boolean isKw = "KW".equalsIgnoreCase(item.getPowerUnit());
            BigDecimal powerKw = isKw
                    ? powerRaw
                    : powerRaw.divide(THOUSAND, ConversionUtils.PRECISION);

            BigDecimal dailyKwh = powerKw.multiply(hours, ConversionUtils.PRECISION);
            BigDecimal periodKwh = dailyKwh.multiply(BigDecimal.valueOf(days), ConversionUtils.PRECISION);
            BigDecimal applianceCost = periodKwh.multiply(tariff, ConversionUtils.PRECISION);

            totalKwLoad = totalKwLoad.add(powerKw);
            totalKwh = totalKwh.add(periodKwh);
            totalCost = totalCost.add(applianceCost);

            tableRows.add(List.of(
                    name,
                    powerRaw.stripTrailingZeros().toPlainString() + (isKw ? " kW" : " W"),
                    hours.stripTrailingZeros().toPlainString() + " h/day",
                    fmt(dailyKwh, request) + " kWh",
                    fmt(periodKwh, request) + " kWh",
                    fmt(applianceCost, request)));
        }

        if (validCount == 0) {
            throw new InvalidConversionException("Enter power and daily usage hours for at least one appliance.");
        }

        String formula = "Energy (kWh) = (Watts / 1000) × Hours/Day × Days; Cost = Energy (kWh) × Tariff";
        String steps = String.format(
                "%d appliance(s) over %d days at tariff %s/kWh -> Total Consumption = %s kWh, Estimated Bill = %s",
                validCount, days, tariff.toPlainString(), fmt(totalKwh, request), fmt(totalCost, request));

        return new CalculatorResult(
                CalculatorType.ELECTRICITY.getDisplayName(),
                "Estimated Electricity Bill",
                fmt(totalCost, request),
                List.of(
                        new MetricItem("Total Consumption", fmt(totalKwh, request) + " kWh"),
                        new MetricItem("Connected Load", fmt(totalKwLoad, request) + " kW"),
                        new MetricItem("Billing Period", days + " days"),
                        new MetricItem("Appliances Included", String.valueOf(validCount))),
                formula,
                steps,
                "Estimate excludes fixed meter charges, slab-based tariffs, fuel surcharges, or taxes.",
                List.of("Appliance", "Power", "Daily Usage", "Daily kWh", "Total kWh", "Est. Cost"),
                tableRows,
                null);
    }

    private String fmt(BigDecimal value, CalculatorRequest request) {
        return ConversionUtils.formatWithSettings(
                value, request.getPrecision(), request.getRoundingMode(), request.getNotation());
    }
}
