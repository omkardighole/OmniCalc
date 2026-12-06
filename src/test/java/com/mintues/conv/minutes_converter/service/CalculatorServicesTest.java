package com.mintues.conv.minutes_converter.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.mintues.conv.minutes_converter.exception.InvalidConversionException;
import com.mintues.conv.minutes_converter.model.CalculatorRequest;
import com.mintues.conv.minutes_converter.model.CalculatorRequest.ApplianceInput;
import com.mintues.conv.minutes_converter.model.CalculatorResult;
import java.util.List;
import org.junit.jupiter.api.Test;

class CalculatorServicesTest {

    @Test
    void emiCalculatorComputesStandardAndZeroInterestLoans() {
        EmiCalculatorService service = new EmiCalculatorService();

        // Standard loan: 100,000 at 12% p.a. for 12 months => r = 0.01, EMI ≈ 8884.88
        CalculatorRequest req = new CalculatorRequest();
        req.setPrincipal("100000");
        req.setAnnualRate("12");
        req.setTenure("1");
        req.setTenureUnit("YEARS");
        req.setPrecision("2");
        req.setRoundingMode("HALF_UP");

        CalculatorResult result = service.calculate(req);
        assertThat(result.primaryValue()).isEqualTo("8884.88");
        assertThat(result.tableRows()).hasSize(12);
        assertThat(result.tableRows().get(11).get(4)).isEqualTo("0.00");
        assertThat(result.chartData()).isNotNull();

        // Zero interest loan: 12,000 over 12 months => EMI = 1000.00
        req.setPrincipal("12000");
        req.setAnnualRate("0");
        req.setTenure("12");
        req.setTenureUnit("MONTHS");
        CalculatorResult zeroInterest = service.calculate(req);
        assertThat(zeroInterest.primaryValue()).isEqualTo("1000.00");

        // Invalid zero principal
        req.setPrincipal("0");
        assertThatThrownBy(() -> service.calculate(req))
                .isInstanceOf(InvalidConversionException.class);
    }

    @Test
    void sipCalculatorComputesGrowthAndZeroReturn() {
        SipCalculatorService service = new SipCalculatorService();

        CalculatorRequest req = new CalculatorRequest();
        req.setPrincipal("10000");
        req.setAnnualRate("12");
        req.setTenure("1");
        req.setTenureUnit("YEARS");
        req.setPrecision("2");

        // 10,000/month at 12% p.a. for 12 months = 128,093.28
        CalculatorResult result = service.calculate(req);
        assertThat(result.primaryValue()).isEqualTo("128093.28");
        assertThat(result.disclaimer()).containsIgnoringCase("not guaranteed");
        assertThat(result.chartData().labels()).containsExactly("Year 1");

        // Zero return
        req.setAnnualRate("0");
        CalculatorResult zeroRate = service.calculate(req);
        assertThat(zeroRate.primaryValue()).isEqualTo("120000.00");
    }

    @Test
    void gstCalculatorHandlesExclusiveInclusiveIntraAndInterState() {
        GstCalculatorService service = new GstCalculatorService();

        // Exclusive 18% intra-state on 1000
        CalculatorRequest req = new CalculatorRequest();
        req.setAmount("1000");
        req.setGstRate("18");
        req.setGstType("EXCLUSIVE");
        req.setTransactionType("INTRA_STATE");
        req.setPrecision("2");

        CalculatorResult excl = service.calculate(req);
        assertThat(excl.primaryValue()).isEqualTo("1180.00");
        assertThat(excl.metrics().get(2).value()).isEqualTo("90.00 / 90.00");
        assertThat(excl.metrics().get(3).value()).isEqualTo("0.00");

        // Inclusive custom 12% inter-state on 1120 -> base 1000, IGST 120
        req.setAmount("1120");
        req.setGstRate("CUSTOM");
        req.setCustomGstRate("12");
        req.setGstType("INCLUSIVE");
        req.setTransactionType("INTER_STATE");
        CalculatorResult incl = service.calculate(req);
        assertThat(incl.primaryValue()).isEqualTo("1000.00");
        assertThat(incl.metrics().get(3).value()).isEqualTo("120.00");
    }

    @Test
    void discountCalculatorSupportsStackedDiscountsAndValidation() {
        DiscountCalculatorService service = new DiscountCalculatorService();

        CalculatorRequest req = new CalculatorRequest();
        req.setOriginalPrice("1000");
        req.setDiscountRates("20, 10");
        req.setPrecision("2");

        // 1000 -> -20% (800) -> -10% (720) => 28% savings
        CalculatorResult result = service.calculate(req);
        assertThat(result.primaryValue()).isEqualTo("720.00");
        assertThat(result.metrics().get(1).value()).isEqualTo("280.00");
        assertThat(result.metrics().get(2).value()).isEqualTo("28.00%");

        req.setDiscountRates("120");
        assertThatThrownBy(() -> service.calculate(req))
                .isInstanceOf(InvalidConversionException.class);
    }

    @Test
    void ageCalculatorHandlesLeapDayAndValidation() {
        AgeCalculatorService service = new AgeCalculatorService();

        CalculatorRequest req = new CalculatorRequest();
        req.setStartDate("2000-02-29");
        req.setEndDate("2025-03-01");

        CalculatorResult result = service.calculate(req);
        assertThat(result.primaryValue()).isEqualTo("25 years, 0 months, 1 days");
        assertThat(result.disclaimer()).contains("Feb 29");

        // Future birth date rejected
        req.setStartDate("2030-01-01");
        assertThatThrownBy(() -> service.calculate(req))
                .isInstanceOf(InvalidConversionException.class);
    }

    @Test
    void dateCalculatorHandlesLeapYearDifferenceWorkingDaysAndAddSubtract() {
        DateCalculatorService service = new DateCalculatorService();

        // Leap year 2024: 2024-02-28 to 2024-03-01 = 2 days (includes Feb 29)
        CalculatorRequest req = new CalculatorRequest();
        req.setDateOperation("DIFF");
        req.setStartDate("2024-02-28");
        req.setEndDate("2024-03-01");
        req.setExcludeWeekends(true);
        CalculatorResult diff = service.calculate(req);
        assertThat(diff.metrics().get(0).value()).isEqualTo("2 days");
        assertThat(diff.metrics().get(1).value()).isEqualTo("2 days");

        // Mon 2026-12-07 to Mon 2026-12-14 -> 7 calendar days, 5 working days
        req.setStartDate("2026-12-07");
        req.setEndDate("2026-12-14");
        CalculatorResult weekDiff = service.calculate(req);
        assertThat(weekDiff.metrics().get(0).value()).isEqualTo("7 days");
        assertThat(weekDiff.metrics().get(1).value()).isEqualTo("5 days");
        assertThat(weekDiff.metrics().get(2).value()).isEqualTo("2 days");

        // Add 1 year to leap day -> 2025-02-28
        req.setDateOperation("ADD");
        req.setStartDate("2024-02-29");
        req.setAddYears("1");
        req.setAddMonths("0");
        req.setAddDays("0");
        CalculatorResult added = service.calculate(req);
        assertThat(added.metrics().get(0).value()).isEqualTo("2025-02-28");
    }

    @Test
    void bmiCalculatorSupportsMetricImperialAndRoundingModes() {
        BmiCalculatorService service = new BmiCalculatorService();

        // 70 kg, 175 cm -> 70 / 3.0625 = 22.857142...
        CalculatorRequest req = new CalculatorRequest();
        req.setHeightUnit("CM");
        req.setHeightPrimary("175");
        req.setWeightUnit("KG");
        req.setWeightValue("70");
        req.setPrecision("2");
        req.setRoundingMode("HALF_UP");

        CalculatorResult metric = service.calculate(req);
        assertThat(metric.primaryValue()).isEqualTo("22.86");
        assertThat(metric.metrics().get(0).value()).isEqualTo("Normal weight");
        assertThat(metric.disclaimer()).contains("NOT a medical diagnosis");

        // Rounding DOWN gives 22.85
        req.setRoundingMode("DOWN");
        assertThat(service.calculate(req).primaryValue()).isEqualTo("22.85");

        // Imperial: 5 ft 10 in, 154 lb
        req.setHeightUnit("FT_IN");
        req.setHeightPrimary("5");
        req.setHeightInches("10");
        req.setWeightUnit("LB");
        req.setWeightValue("154");
        req.setRoundingMode("HALF_UP");
        assertThat(service.calculate(req).primaryValue()).isEqualTo("22.10");
    }

    @Test
    void electricityCalculatorHandlesMultipleAppliances() {
        ElectricityCalculatorService service = new ElectricityCalculatorService();

        CalculatorRequest req = new CalculatorRequest();
        req.setTariffPerKwh("8");
        req.setBillingDays("30");
        req.setPrecision("2");
        req.setAppliances(List.of(
                new ApplianceInput("Fan", "100", "W", "10"),     // 1 kWh/day * 30 = 30 kWh => 240
                new ApplianceInput("AC", "1.5", "KW", "4")       // 6 kWh/day * 30 = 180 kWh => 1440
        ));

        CalculatorResult result = service.calculate(req);
        assertThat(result.primaryValue()).isEqualTo("1680.00");
        assertThat(result.metrics().get(0).value()).isEqualTo("210.00 kWh");
        assertThat(result.tableRows()).hasSize(2);
    }
}
