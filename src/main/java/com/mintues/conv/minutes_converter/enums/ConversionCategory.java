package com.mintues.conv.minutes_converter.enums;

import com.mintues.conv.minutes_converter.exception.InvalidConversionException;
import java.util.Arrays;

/**
 * Defines all conversion categories supported by the Universal Converter.
 */
public enum ConversionCategory {

    TIME("time", "Time Conversions", "⏱️", "Seconds, minutes, hours, days, weeks, months, years, 12h/24h & duration"),
    LENGTH("length", "Length & Distance", "📏", "mm, cm, m, km, inch, feet, yard, mile, nautical mile, µm, nm"),
    WEIGHT("weight", "Weight & Mass", "⚖️", "µg, mg, g, kg, tonne, pound, ounce, stone, US ton"),
    TEMPERATURE("temperature", "Temperature", "🌡️", "Celsius, Fahrenheit, Kelvin, Rankine"),
    AREA("area", "Area", "📐", "sq m, sq ft, sq km, sq mile, acre, hectare, guntha, bigha, are"),
    VOLUME("volume", "Volume", "🧪", "mL, L, kL, gallon, cup, tbsp, tsp, cubic meter, cubic feet, cc"),
    SPEED("speed", "Speed", "🚀", "km/h, m/s, mph, knot, Mach"),
    DIGITAL_STORAGE("digital-storage", "Digital Storage", "💾", "Bit, Byte, KB/KiB, MB/MiB, GB/GiB, TB, PB, Mbps to MB/s"),
    NUMBER_SYSTEM("number-system", "Number System", "🔢", "Decimal, Binary, Octal, Hexadecimal, Roman Numerals, ASCII"),
    DATA_CS("data-cs", "Data & Computer Science", "💻", "Unicode, ASCII, BCD, Degrees/Radians/Gradians, RGB, HEX, HSL"),
    CURRENCY("currency", "Currency", "💱", "INR, USD, EUR, GBP, AED, JPY, CAD, AUD, SGD (live rates)"),
    MATHEMATICS("mathematics", "Mathematics", "➗", "Fractions, decimals, percentages, ratios, scientific notation"),
    ENERGY_POWER("energy-power", "Energy & Power", "⚡", "Joule, kJ, Calorie, kcal, kWh, Watt, kW, Horsepower, BTU, eV"),
    PRESSURE("pressure", "Pressure", "🎈", "Pascal, kPa, Bar, PSI, Atmosphere, mmHg"),
    FUEL("fuel", "Fuel & Consumption", "⛽", "km/L, L/100 km, US/UK MPG, fuel cost & efficiency"),
    OTHER("other", "Other Useful Conversions", "🧰", "Shoe/clothing sizes, cooking, paper sizes, Hz, A, V, Ohm, Tesla, density, torque");

    private final String slug;
    private final String displayName;
    private final String icon;
    private final String description;

    ConversionCategory(String slug, String displayName, String icon, String description) {
        this.slug = slug;
        this.displayName = displayName;
        this.icon = icon;
        this.description = description;
    }

    public String getSlug() {
        return slug;
    }

    public String getDisplayName() {
        return displayName;
    }

    public String getIcon() {
        return icon;
    }

    public String getDescription() {
        return description;
    }

    public static ConversionCategory fromSlug(String slug) {
        return Arrays.stream(values())
                .filter(category -> category.slug.equalsIgnoreCase(slug))
                .findFirst()
                .orElseThrow(() -> new InvalidConversionException("Unsupported conversion category: " + slug));
    }
}
