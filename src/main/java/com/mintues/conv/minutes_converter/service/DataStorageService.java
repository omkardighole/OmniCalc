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
 * Handles Digital Storage (decimal & binary) and Data Transfer Rate conversions (Category H).
 */
@Service
public class DataStorageService {

    private static final Map<String, BigDecimal> TO_BITS = Map.ofEntries(
            Map.entry("bit", BigDecimal.ONE),
            Map.entry("B", new BigDecimal("8")),
            // Decimal (SI)
            Map.entry("KB", new BigDecimal("8000")),
            Map.entry("MB", new BigDecimal("8000000")),
            Map.entry("GB", new BigDecimal("8000000000")),
            Map.entry("TB", new BigDecimal("8000000000000")),
            Map.entry("PB", new BigDecimal("8000000000000000")),
            // Binary (IEC)
            Map.entry("KiB", new BigDecimal("8192")),
            Map.entry("MiB", new BigDecimal("8388608")),
            Map.entry("GiB", new BigDecimal("8589934592")),
            Map.entry("TiB", new BigDecimal("8796093022208"))
    );

    private static final Map<String, BigDecimal> RATE_TO_MBPS = Map.of(
            "Mbps", BigDecimal.ONE,
            "MBps", new BigDecimal("8")
    );

    private static final List<UnitOption> UNITS = List.of(
            new UnitOption("bit", "Bit (b)"),
            new UnitOption("B", "Byte (B)"),
            new UnitOption("KB", "Kilobyte (KB, 10³)"),
            new UnitOption("KiB", "Kibibyte (KiB, 2¹⁰)"),
            new UnitOption("MB", "Megabyte (MB, 10⁶)"),
            new UnitOption("MiB", "Mebibyte (MiB, 2²⁰)"),
            new UnitOption("GB", "Gigabyte (GB, 10⁹)"),
            new UnitOption("GiB", "Gibibyte (GiB, 2³⁰)"),
            new UnitOption("TB", "Terabyte (TB, 10¹²)"),
            new UnitOption("TiB", "Tebibyte (TiB, 2⁴⁰)"),
            new UnitOption("PB", "Petabyte (PB, 10¹⁵)"),
            new UnitOption("Mbps", "Megabits/sec (Mbps)"),
            new UnitOption("MBps", "Megabytes/sec (MB/s)")
    );

    public List<UnitOption> getUnits() {
        return UNITS;
    }

    public UniversalConversionResult convert(ConversionRequest request) {
        String source = ConversionUtils.requireNonBlank(request.getSourceUnit(), "Source unit");
        String target = ConversionUtils.requireNonBlank(request.getTargetUnit(), "Target unit");

        BigDecimal input = ConversionUtils.requireNonNegative(
                ConversionUtils.parseDecimal(request.getValue(), "Storage value"),
                "Storage value");

        boolean sourceIsRate = RATE_TO_MBPS.containsKey(source);
        boolean targetIsRate = RATE_TO_MBPS.containsKey(target);

        if (sourceIsRate && targetIsRate) {
            return ConversionUtils.buildLinearResult(
                    ConversionCategory.DIGITAL_STORAGE.getDisplayName(),
                    request,
                    input,
                    source,
                    target,
                    RATE_TO_MBPS.get(source),
                    RATE_TO_MBPS.get(target),
                    "1 Byte/s = 8 bits/s (1 MB/s = 8 Mbps).");
        }

        if (sourceIsRate != targetIsRate) {
            throw new InvalidConversionException("Cannot convert between data rate (Mbps, MB/s) and storage size.");
        }

        BigDecimal sourceFactor = TO_BITS.get(source);
        BigDecimal targetFactor = TO_BITS.get(target);
        if (sourceFactor == null || targetFactor == null) {
            throw new InvalidConversionException("Unsupported digital storage unit.");
        }

        return ConversionUtils.buildLinearResult(
                ConversionCategory.DIGITAL_STORAGE.getDisplayName(),
                request,
                input,
                source,
                target,
                sourceFactor,
                targetFactor,
                "Decimal units (KB, MB, GB) use powers of 1,000; binary units (KiB, MiB, GiB) use powers of 1,024.");
    }
}
