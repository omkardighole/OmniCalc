package com.mintues.conv.minutes_converter.service;

import com.mintues.conv.minutes_converter.enums.ConversionCategory;
import com.mintues.conv.minutes_converter.exception.InvalidConversionException;
import com.mintues.conv.minutes_converter.model.ConversionRequest;
import com.mintues.conv.minutes_converter.model.ConversionResult;
import com.mintues.conv.minutes_converter.model.UnitOption;
import com.mintues.conv.minutes_converter.model.UniversalConversionResult;
import java.math.BigDecimal;
import java.time.Duration;
import java.time.LocalTime;
import java.time.format.DateTimeFormatter;
import java.time.format.DateTimeParseException;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import org.springframework.stereotype.Service;

/**
 * Handles all Time conversions (Category A), including the classic Minutes-to-Years-Months-Days breakdown,
 * 12h/24h format conversion, and Start-to-End Duration calculation.
 */
@Service
public class TimeConversionService {

    private static final Map<String, BigDecimal> TO_SECONDS = Map.of(
            "us", new BigDecimal("0.000001"),
            "ms", new BigDecimal("0.001"),
            "s", BigDecimal.ONE,
            "min", new BigDecimal("60"),
            "h", new BigDecimal("3600"),
            "d", new BigDecimal("86400"),
            "wk", new BigDecimal("604800"),
            "mo", new BigDecimal("2592000"),   // 30 days * 86400
            "yr", new BigDecimal("31536000")   // 365 days * 86400
    );

    private static final List<UnitOption> UNITS = List.of(
            new UnitOption("us", "Microseconds (µs)"),
            new UnitOption("ms", "Milliseconds (ms)"),
            new UnitOption("s", "Seconds (s)"),
            new UnitOption("min", "Minutes (min)"),
            new UnitOption("h", "Hours (h)"),
            new UnitOption("d", "Days (d)"),
            new UnitOption("wk", "Weeks (wk)"),
            new UnitOption("mo", "Months (30-day)"),
            new UnitOption("yr", "Years (365-day)"),
            new UnitOption("MINUTES_YMD", "Minutes → Years, Months & Days"),
            new UnitOption("TIME_12", "12-Hour Time (hh:mm a)"),
            new UnitOption("TIME_24", "24-Hour Time (HH:mm)"),
            new UnitOption("DURATION", "Duration Calculator (Start → End)")
    );

    private final MinutesConversionService minutesConversionService;

    public TimeConversionService(MinutesConversionService minutesConversionService) {
        this.minutesConversionService = minutesConversionService;
    }

    public List<UnitOption> getUnits() {
        return UNITS;
    }

    public UniversalConversionResult convert(ConversionRequest request) {
        String source = ConversionUtils.requireNonBlank(request.getSourceUnit(), "Source unit");
        String target = ConversionUtils.requireNonBlank(request.getTargetUnit(), "Target unit");

        if ("DURATION".equals(source) || "DURATION".equals(target)) {
            return calculateDuration(request.getValue(), request.getSecondaryValue());
        }

        if ("MINUTES_YMD".equals(source) || "MINUTES_YMD".equals(target)) {
            return convertMinutesToYmd(request.getValue());
        }

        if ("TIME_12".equals(source) && "TIME_24".equals(target)) {
            return convert12To24(request.getValue());
        }

        if ("TIME_24".equals(source) && "TIME_12".equals(target)) {
            return convert24To12(request.getValue());
        }

        if ("TIME_12".equals(source) || "TIME_12".equals(target)
                || "TIME_24".equals(source) || "TIME_24".equals(target)) {
            throw new InvalidConversionException("Select 12-Hour Time and 24-Hour Time to convert clock formats.");
        }

        BigDecimal sourceFactor = TO_SECONDS.get(source);
        BigDecimal targetFactor = TO_SECONDS.get(target);
        if (sourceFactor == null || targetFactor == null) {
            throw new InvalidConversionException("Unsupported time unit selection.");
        }

        BigDecimal input = ConversionUtils.requireNonNegative(
                ConversionUtils.parseDecimal(request.getValue(), "Time value"),
                "Time value");

        return ConversionUtils.buildLinearResult(
                ConversionCategory.TIME.getDisplayName(),
                request,
                input,
                source,
                target,
                sourceFactor,
                targetFactor,
                "Uses 1 month = 30 days and 1 year = 365 days.");
    }

    private UniversalConversionResult convertMinutesToYmd(String rawMinutes) {
        String trimmed = ConversionUtils.requireNonBlank(rawMinutes, "Minutes");
        long minutes;
        try {
            minutes = Long.parseLong(trimmed);
        } catch (NumberFormatException ex) {
            throw new InvalidConversionException("Minutes must be a valid whole number.");
        }

        try {
            ConversionResult result = minutesConversionService.convert(minutes);
            String note = String.format(
                    "Total days: %d | Remainder: %dh %dm (1 day = 1440 min, 1 month = 30 days, 1 year = 365 days)",
                    result.totalDays(), result.remainingHours(), result.remainingMinutes());
            String steps = String.format(
                    "%d ÷ 1440 = %d days -> %d ÷ 365 = %d years, remainder ÷ 30 = %d months, %d days",
                    minutes, result.totalDays(), result.totalDays(), result.years(), result.months(), result.days());
            return new UniversalConversionResult(
                    ConversionCategory.TIME.getDisplayName(),
                    trimmed,
                    "min",
                    "YMD",
                    result.formatted(),
                    note,
                    "Days = min ÷ 1440; Years = Days ÷ 365; Months = (Days % 365) ÷ 30; Days = (Days % 365) % 30",
                    "1440 min/day, 30 days/month, 365 days/year",
                    steps);
        } catch (IllegalArgumentException ex) {
            throw new InvalidConversionException(ex.getMessage(), ex);
        }
    }

    private UniversalConversionResult convert12To24(String rawTime) {
        String trimmed = ConversionUtils.requireNonBlank(rawTime, "12-hour time").toUpperCase(Locale.ROOT);
        DateTimeFormatter parser = DateTimeFormatter.ofPattern("h:mm a", Locale.ROOT);
        try {
            LocalTime time = LocalTime.parse(trimmed, parser);
            String formatted = time.format(DateTimeFormatter.ofPattern("HH:mm"));
            return new UniversalConversionResult(
                    ConversionCategory.TIME.getDisplayName(),
                    trimmed,
                    "12-hour",
                    "24-hour",
                    formatted,
                    "Example input format: 02:30 PM or 9:05 AM");
        } catch (DateTimeParseException ex) {
            throw new InvalidConversionException("Enter 12-hour time like '02:30 PM' or '9:05 AM'.");
        }
    }

    private UniversalConversionResult convert24To12(String rawTime) {
        String trimmed = ConversionUtils.requireNonBlank(rawTime, "24-hour time");
        DateTimeFormatter parser = DateTimeFormatter.ofPattern("H:mm");
        try {
            LocalTime time = LocalTime.parse(trimmed, parser);
            String formatted = time.format(DateTimeFormatter.ofPattern("hh:mm a", Locale.ROOT));
            return new UniversalConversionResult(
                    ConversionCategory.TIME.getDisplayName(),
                    trimmed,
                    "24-hour",
                    "12-hour",
                    formatted,
                    "Example input format: 14:30 or 09:05");
        } catch (DateTimeParseException ex) {
            throw new InvalidConversionException("Enter 24-hour time like '14:30' or '09:05'.");
        }
    }

    private UniversalConversionResult calculateDuration(String rawStart, String rawEnd) {
        String startText = ConversionUtils.requireNonBlank(rawStart, "Start time");
        String endText = ConversionUtils.requireNonBlank(rawEnd, "End time");
        DateTimeFormatter parser = DateTimeFormatter.ofPattern("H:mm");
        try {
            LocalTime start = LocalTime.parse(startText, parser);
            LocalTime end = LocalTime.parse(endText, parser);
            Duration duration = Duration.between(start, end);
            boolean overnight = false;
            if (duration.isNegative()) {
                duration = duration.plusHours(24);
                overnight = true;
            }
            long totalMinutes = duration.toMinutes();
            long hours = totalMinutes / 60;
            long minutes = totalMinutes % 60;
            String formatted = String.format("%d hours %d minutes (%d total minutes)", hours, minutes, totalMinutes);
            String note = overnight
                    ? "End time is earlier than start time; treated as crossing midnight (+24h)."
                    : "Format: HH:mm (24-hour), e.g., 09:30 to 17:45.";
            return new UniversalConversionResult(
                    ConversionCategory.TIME.getDisplayName(),
                    startText + " → " + endText,
                    "Start",
                    "End",
                    formatted,
                    note);
        } catch (DateTimeParseException ex) {
            throw new InvalidConversionException("Enter start and end times in HH:mm format (e.g. 09:30 and 17:45).");
        }
    }
}
