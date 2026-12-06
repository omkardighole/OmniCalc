package com.mintues.conv.minutes_converter.service;

import com.mintues.conv.minutes_converter.model.ConversionResult;
import org.springframework.stereotype.Service;

/**
 * Converts minutes into years, months, and days using the fixed calendar convention:
 * 1 day = 1440 minutes, 1 year = 365 days, 1 month = 30 days.
 */
@Service
public class MinutesConversionService {

    public static final long MINUTES_PER_HOUR = 60L;
    public static final long MINUTES_PER_DAY = 1440L;
    public static final long DAYS_PER_YEAR = 365L;
    public static final long DAYS_PER_MONTH = 30L;

    public ConversionResult convert(long totalMinutes) {
        if (totalMinutes < 0) {
            throw new IllegalArgumentException("Minutes must be zero or a positive number.");
        }

        long totalDays = totalMinutes / MINUTES_PER_DAY;
        long years = totalDays / DAYS_PER_YEAR;
        long remainingAfterYears = totalDays % DAYS_PER_YEAR;
        int months = (int) (remainingAfterYears / DAYS_PER_MONTH);
        long days = remainingAfterYears % DAYS_PER_MONTH;

        long leftoverMinutesInDay = totalMinutes % MINUTES_PER_DAY;
        long remainingHours = leftoverMinutesInDay / MINUTES_PER_HOUR;
        long remainingMinutes = leftoverMinutesInDay % MINUTES_PER_HOUR;

        String formatted = String.format("%d YEARS %d MONTHS %d DAYS", years, months, days);

        return new ConversionResult(
                totalMinutes,
                totalDays,
                years,
                months,
                days,
                remainingHours,
                remainingMinutes,
                formatted);
    }
}
