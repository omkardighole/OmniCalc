package com.mintues.conv.minutes_converter.service;

import com.mintues.conv.minutes_converter.enums.CalculatorType;
import com.mintues.conv.minutes_converter.exception.InvalidConversionException;
import com.mintues.conv.minutes_converter.model.CalculatorRequest;
import com.mintues.conv.minutes_converter.model.CalculatorResult;
import com.mintues.conv.minutes_converter.model.CalculatorResult.MetricItem;
import java.time.LocalDate;
import java.time.Month;
import java.time.Period;
import java.time.format.DateTimeFormatter;
import java.time.temporal.ChronoUnit;
import java.util.List;
import org.springframework.stereotype.Service;

/**
 * Calculates exact age using Java's Date API (LocalDate, Period, ChronoUnit),
 * total days lived, approximate hours/minutes, and next birthday countdown.
 */
@Service
public class AgeCalculatorService {

    private static final DateTimeFormatter DISPLAY_DATE = DateTimeFormatter.ofPattern("dd MMM yyyy");

    public CalculatorResult calculate(CalculatorRequest request) {
        LocalDate birthDate = ConversionUtils.parseDate(request.getStartDate(), "Date of birth");
        LocalDate asOfDate = (request.getEndDate() == null || request.getEndDate().trim().isEmpty())
                ? LocalDate.now()
                : ConversionUtils.parseDate(request.getEndDate(), "Target date");

        if (birthDate.isAfter(asOfDate)) {
            throw new InvalidConversionException("Date of birth cannot be after the target date (" + asOfDate + ").");
        }

        Period period = Period.between(birthDate, asOfDate);
        long totalDays = ChronoUnit.DAYS.between(birthDate, asOfDate);
        long approxHours = Math.multiplyExact(totalDays, 24L);
        long approxMinutes = Math.multiplyExact(totalDays, 1440L);

        LocalDate nextBirthday = computeNextBirthday(birthDate, asOfDate);
        long daysUntilBirthday = ChronoUnit.DAYS.between(asOfDate, nextBirthday);

        String primary = String.format("%d years, %d months, %d days",
                period.getYears(), period.getMonths(), period.getDays());
        String birthdayCountdown = daysUntilBirthday == 0
                ? "Today (" + nextBirthday.format(DISPLAY_DATE) + ")"
                : daysUntilBirthday + " days (" + nextBirthday.format(DISPLAY_DATE) + ")";

        String formula = "Age = Period.between(birthDate, targetDate); Days = ChronoUnit.DAYS.between(birthDate, targetDate)";
        String steps = String.format(
                "From %s to %s -> %dY %dM %dD (%d total days ≈ %,d hours ≈ %,d minutes)",
                birthDate, asOfDate, period.getYears(), period.getMonths(), period.getDays(),
                totalDays, approxHours, approxMinutes);

        String leapNote = (birthDate.getMonth() == Month.FEBRUARY && birthDate.getDayOfMonth() == 29)
                ? "Born on Feb 29 (leap day): non-leap-year birthdays observe Feb 28. Hours/minutes assume 24h/day from 00:00."
                : "Hours and minutes are approximate (calculated from calendar days × 24 and × 1,440).";

        return new CalculatorResult(
                CalculatorType.AGE.getDisplayName(),
                "Exact Age",
                primary,
                List.of(
                        new MetricItem("Total Days Lived", String.format("%,d days", totalDays)),
                        new MetricItem("Approx. Hours", String.format("%,d hours", approxHours)),
                        new MetricItem("Approx. Minutes", String.format("%,d minutes", approxMinutes)),
                        new MetricItem("Next Birthday", birthdayCountdown)),
                formula,
                steps,
                leapNote,
                List.of(),
                List.of(),
                null);
    }

    private LocalDate computeNextBirthday(LocalDate birthDate, LocalDate asOfDate) {
        LocalDate thisYearBirthday = birthDate.withYear(asOfDate.getYear());
        if (thisYearBirthday.isBefore(asOfDate)) {
            return birthDate.withYear(asOfDate.getYear() + 1);
        }
        return thisYearBirthday;
    }
}
