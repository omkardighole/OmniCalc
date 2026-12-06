package com.mintues.conv.minutes_converter.enums;

import com.mintues.conv.minutes_converter.exception.InvalidConversionException;
import java.util.Arrays;

/**
 * Defines all special-purpose calculators available in the Calculators dashboard section.
 */
public enum CalculatorType {

    EMI("emi", "EMI Calculator", "🏦", "Monthly loan EMI, total interest, amortization schedule & chart"),
    SIP("sip", "SIP Calculator", "📈", "Monthly investment growth, invested total & estimated returns chart"),
    GST("gst", "GST Calculator", "🧾", "Exclusive & inclusive GST with CGST, SGST and IGST breakdown"),
    DISCOUNT("discount", "Discount Calculator", "🏷️", "Single or stacked multiple discounts, savings amount & %"),
    AGE("age", "Age Calculator", "🎂", "Age in years/months/days, total days lived & next birthday"),
    DATE("date", "Date Calculator", "📅", "Date difference, add/subtract period & working days"),
    BMI("bmi", "BMI Calculator", "🩺", "Adult Body Mass Index (cm or ft/in, kg or lb) & categories"),
    ELECTRICITY("electricity", "Electricity Calculator", "💡", "Multi-appliance kWh consumption & estimated electricity bill");

    private final String slug;
    private final String displayName;
    private final String icon;
    private final String description;

    CalculatorType(String slug, String displayName, String icon, String description) {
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

    public static CalculatorType fromSlug(String slug) {
        return Arrays.stream(values())
                .filter(type -> type.slug.equalsIgnoreCase(slug))
                .findFirst()
                .orElseThrow(() -> new InvalidConversionException("Unsupported calculator: " + slug));
    }
}
