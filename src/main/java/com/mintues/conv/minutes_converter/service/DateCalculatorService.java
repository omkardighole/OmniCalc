package com.mintues.conv.minutes_converter.service;

import com.mintues.conv.minutes_converter.enums.CalculatorType;
import com.mintues.conv.minutes_converter.exception.InvalidConversionException;
import com.mintues.conv.minutes_converter.model.CalculatorRequest;
import com.mintues.conv.minutes_converter.model.CalculatorResult;
import com.mintues.conv.minutes_converter.model.CalculatorResult.MetricItem;
import java.time.DayOfWeek;
import java.time.LocalDate;
import java.time.Period;
import java.time.format.DateTimeFormatter;
import java.time.temporal.ChronoUnit;
import java.util.List;
import org.springframework.stereotype.Service;

/**
 * Calculates differences between two dates (including optional weekend exclusion / working days)
 * and adds or subtracts years, months, and days with full leap-year support.
 */
@Service
public class DateCalculatorService {

    private static final DateTimeFormatter DISPLAY_DATE = DateTimeFormatter.ofPattern("EEE, dd MMM yyyy");

    public CalculatorResult calculate(CalculatorRequest request) {
        String operation = ConversionUtils.requireNonBlank(request.getDateOperation(), "Date operation");
        return switch (operation.toUpperCase()) {
            case "DIFF" -> calculateDifference(request);
            case "ADD" -> shiftDate(request, true);
            case "SUBTRACT" -> shiftDate(request, false);
            default -> throw new InvalidConversionException("Unsupported date operation: " + operation);
        };
    }

    private CalculatorResult calculateDifference(CalculatorRequest request) {
        LocalDate d1 = ConversionUtils.parseDate(request.getStartDate(), "Start date");
        LocalDate d2 = ConversionUtils.parseDate(request.getEndDate(), "End date");

        LocalDate start = d1.isAfter(d2) ? d2 : d1;
        LocalDate end = d1.isAfter(d2) ? d1 : d2;

        Period period = Period.between(start, end);
        long totalDays = ChronoUnit.DAYS.between(start, end);
        long weeks = totalDays / 7;
        long extraDays = totalDays % 7;

        long workingDays = countWorkingDays(start, end);
        long weekendDays = totalDays - workingDays;
        long effectiveDays = request.isExcludeWeekends() ? workingDays : totalDays;

        String primary = String.format("%d years, %d months, %d days",
                period.getYears(), period.getMonths(), period.getDays());
        String steps = String.format(
                "Between %s and %s: %d calendar days (%d weeks, %d days). Weekdays (Mon–Fri): %d, Weekend days: %d.",
                start, end, totalDays, weeks, extraDays, workingDays, weekendDays);

        return new CalculatorResult(
                CalculatorType.DATE.getDisplayName(),
                "Date Difference",
                primary,
                List.of(
                        new MetricItem("Total Calendar Days", String.format("%,d days", totalDays)),
                        new MetricItem("Working Days (Mon–Fri)", String.format("%,d days", workingDays)),
                        new MetricItem("Weekend Days", String.format("%,d days", weekendDays)),
                        new MetricItem(
                                request.isExcludeWeekends() ? "Selected Count (Weekends Excluded)" : "Selected Count (All Days)",
                                String.format("%,d days", effectiveDays))),
                "Period.between(start, end) & ChronoUnit.DAYS.between(start, end)",
                steps,
                "Leap years (including Feb 29) are handled automatically by java.time.LocalDate. Working days count Monday–Friday inclusive of start date and exclusive of end date.",
                List.of(),
                List.of(),
                null);
    }

    private CalculatorResult shiftDate(CalculatorRequest request, boolean add) {
        LocalDate start = ConversionUtils.parseDate(request.getStartDate(), "Start date");
        int years = parseOptionalNonNegativeInt(request.getAddYears(), "Years");
        int months = parseOptionalNonNegativeInt(request.getAddMonths(), "Months");
        int days = parseOptionalNonNegativeInt(request.getAddDays(), "Days");

        LocalDate resultDate = add
                ? start.plusYears(years).plusMonths(months).plusDays(days)
                : start.minusYears(years).minusMonths(months).minusDays(days);

        String opLabel = add ? "Add" : "Subtract";
        String formula = String.format("Result Date = Start Date %s (%dY, %dM, %dD)",
                add ? "+" : "-", years, months, days);
        String steps = String.format("%s %s %d years, %d months, %d days = %s",
                start, add ? "+" : "-", years, months, days, resultDate.format(DISPLAY_DATE));

        return new CalculatorResult(
                CalculatorType.DATE.getDisplayName(),
                opLabel + " Date Result",
                resultDate.format(DISPLAY_DATE),
                List.of(
                        new MetricItem("ISO Date", resultDate.toString()),
                        new MetricItem("Day of Week", resultDate.getDayOfWeek().toString()),
                        new MetricItem("Leap Year?", resultDate.isLeapYear() ? "Yes (" + resultDate.getYear() + ")" : "No")),
                formula,
                steps,
                "Uses java.time.LocalDate calendar arithmetic (handles month lengths and leap years accurately).",
                List.of(),
                List.of(),
                null);
    }

    private long countWorkingDays(LocalDate start, LocalDate end) {
        long days = 0;
        LocalDate cursor = start;
        while (cursor.isBefore(end)) {
            DayOfWeek dow = cursor.getDayOfWeek();
            if (dow != DayOfWeek.SATURDAY && dow != DayOfWeek.SUNDAY) {
                days++;
            }
            cursor = cursor.plusDays(1);
        }
        return days;
    }

    private int parseOptionalNonNegativeInt(String raw, String fieldName) {
        if (raw == null || raw.trim().isEmpty()) {
            return 0;
        }
        return ConversionUtils.parseIntInRange(raw, 0, 10_000, fieldName);
    }
}
