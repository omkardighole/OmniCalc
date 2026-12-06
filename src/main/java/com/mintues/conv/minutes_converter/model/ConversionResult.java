package com.mintues.conv.minutes_converter.model;

/**
 * Immutable result of converting a duration in minutes into years, months, days,
 * and leftover hours/minutes (using 1440 minutes/day, 365 days/year, 30 days/month).
 */
public record ConversionResult(
        long totalMinutes,
        long totalDays,
        long years,
        int months,
        long days,
        long remainingHours,
        long remainingMinutes,
        String formatted) {
}
