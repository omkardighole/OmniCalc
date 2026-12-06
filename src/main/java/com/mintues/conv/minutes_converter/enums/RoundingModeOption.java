package com.mintues.conv.minutes_converter.enums;

import com.mintues.conv.minutes_converter.exception.InvalidConversionException;
import java.math.RoundingMode;
import java.util.Arrays;

/**
 * Supported BigDecimal rounding modes selectable across converters and calculators.
 */
public enum RoundingModeOption {

    HALF_UP("HALF_UP", "Half Up (Standard)", RoundingMode.HALF_UP),
    HALF_EVEN("HALF_EVEN", "Half Even (Banker's)", RoundingMode.HALF_EVEN),
    UP("UP", "Up (Away from zero)", RoundingMode.UP),
    DOWN("DOWN", "Down (Toward zero)", RoundingMode.DOWN),
    CEILING("CEILING", "Ceiling (+Infinity)", RoundingMode.CEILING),
    FLOOR("FLOOR", "Floor (-Infinity)", RoundingMode.FLOOR);

    private final String code;
    private final String label;
    private final RoundingMode roundingMode;

    RoundingModeOption(String code, String label, RoundingMode roundingMode) {
        this.code = code;
        this.label = label;
        this.roundingMode = roundingMode;
    }

    public String getCode() {
        return code;
    }

    public String getLabel() {
        return label;
    }

    public RoundingMode getRoundingMode() {
        return roundingMode;
    }

    public static RoundingModeOption fromCode(String code) {
        if (code == null || code.trim().isEmpty()) {
            return HALF_UP;
        }
        return Arrays.stream(values())
                .filter(opt -> opt.code.equalsIgnoreCase(code.trim()))
                .findFirst()
                .orElseThrow(() -> new InvalidConversionException("Unsupported rounding mode: " + code));
    }
}
