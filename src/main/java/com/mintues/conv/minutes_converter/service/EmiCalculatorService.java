package com.mintues.conv.minutes_converter.service;

import com.mintues.conv.minutes_converter.enums.CalculatorType;
import com.mintues.conv.minutes_converter.exception.InvalidConversionException;
import com.mintues.conv.minutes_converter.model.CalculatorRequest;
import com.mintues.conv.minutes_converter.model.CalculatorResult;
import com.mintues.conv.minutes_converter.model.CalculatorResult.ChartData;
import com.mintues.conv.minutes_converter.model.CalculatorResult.MetricItem;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.ArrayList;
import java.util.List;
import org.springframework.stereotype.Service;

/**
 * Calculates reducing-balance loan EMI, total interest, total repayment,
 * monthly amortization schedule, and principal vs. interest chart data.
 */
@Service
public class EmiCalculatorService {

    private static final BigDecimal TWELVE_HUNDRED = new BigDecimal("1200");

    public CalculatorResult calculate(CalculatorRequest request) {
        BigDecimal principal = ConversionUtils.requirePositive(
                ConversionUtils.parseDecimal(request.getPrincipal(), "Loan amount"),
                "Loan amount");
        BigDecimal annualRate = ConversionUtils.requireNonNegative(
                ConversionUtils.parseDecimal(request.getAnnualRate(), "Annual interest rate"),
                "Annual interest rate");
        if (annualRate.compareTo(new BigDecimal("100")) > 0) {
            throw new InvalidConversionException("Annual interest rate cannot exceed 100%.");
        }

        int tenureInput = ConversionUtils.parseIntInRange(request.getTenure(), 1, 600, "Loan tenure");
        int months = "YEARS".equalsIgnoreCase(request.getTenureUnit()) ? tenureInput * 12 : tenureInput;
        if (months > 600) {
            throw new InvalidConversionException("Total loan tenure cannot exceed 600 months (50 years).");
        }

        BigDecimal monthlyRate = annualRate.divide(TWELVE_HUNDRED, ConversionUtils.PRECISION);
        BigDecimal emi;
        if (monthlyRate.compareTo(BigDecimal.ZERO) == 0) {
            emi = principal.divide(BigDecimal.valueOf(months), ConversionUtils.PRECISION);
        } else {
            BigDecimal onePlusR = BigDecimal.ONE.add(monthlyRate);
            BigDecimal power = onePlusR.pow(months, ConversionUtils.PRECISION);
            BigDecimal numerator = principal.multiply(monthlyRate, ConversionUtils.PRECISION).multiply(power, ConversionUtils.PRECISION);
            BigDecimal denominator = power.subtract(BigDecimal.ONE);
            emi = numerator.divide(denominator, ConversionUtils.PRECISION);
        }

        BigDecimal emiRounded = emi.setScale(2, RoundingMode.HALF_UP);
        List<List<String>> scheduleRows = new ArrayList<>();
        BigDecimal balance = principal;
        BigDecimal totalInterest = BigDecimal.ZERO;

        for (int m = 1; m <= months; m++) {
            BigDecimal interestForMonth = balance.multiply(monthlyRate, ConversionUtils.PRECISION)
                    .setScale(2, RoundingMode.HALF_UP);
            BigDecimal principalForMonth;
            BigDecimal monthPayment;

            if (m == months) {
                principalForMonth = balance.setScale(2, RoundingMode.HALF_UP);
                monthPayment = principalForMonth.add(interestForMonth);
                balance = BigDecimal.ZERO;
            } else {
                principalForMonth = emiRounded.subtract(interestForMonth);
                if (principalForMonth.compareTo(balance) > 0) {
                    principalForMonth = balance;
                }
                monthPayment = principalForMonth.add(interestForMonth);
                balance = balance.subtract(principalForMonth);
            }

            totalInterest = totalInterest.add(interestForMonth);

            scheduleRows.add(List.of(
                    String.valueOf(m),
                    fmt(monthPayment, request),
                    fmt(principalForMonth, request),
                    fmt(interestForMonth, request),
                    fmt(balance.max(BigDecimal.ZERO), request)));
        }

        BigDecimal totalPayment = principal.add(totalInterest);

        String formula = "EMI = [P × r × (1 + r)^n] / [(1 + r)^n - 1]";
        String steps = String.format(
                "P = %s, Annual Rate = %s%% (r = %s/month), Tenure n = %d months -> EMI = %s, Total Interest = %s",
                principal.toPlainString(),
                annualRate.toPlainString(),
                ConversionUtils.formatWithSettings(monthlyRate, "6", "HALF_UP", "STANDARD"),
                months,
                fmt(emi, request),
                fmt(totalInterest, request));

        ChartData chartData = new ChartData(
                "DOUGHNUT",
                "Principal vs Total Interest",
                List.of("Principal", "Total Interest"),
                List.of(principal.setScale(2, RoundingMode.HALF_UP), totalInterest.setScale(2, RoundingMode.HALF_UP)),
                List.of(),
                "Amount",
                "");

        return new CalculatorResult(
                CalculatorType.EMI.getDisplayName(),
                "Monthly EMI",
                fmt(emi, request),
                List.of(
                        new MetricItem("Principal Amount", fmt(principal, request)),
                        new MetricItem("Total Interest Payable", fmt(totalInterest, request)),
                        new MetricItem("Total Repayment", fmt(totalPayment, request)),
                        new MetricItem("Total Months", String.valueOf(months))),
                formula,
                steps,
                "Uses standard reducing-balance amortization; final month adjusts by rounding residue to reach 0 balance.",
                List.of("Month", "Payment", "Principal", "Interest", "Closing Balance"),
                scheduleRows,
                chartData);
    }

    private String fmt(BigDecimal value, CalculatorRequest request) {
        return ConversionUtils.formatWithSettings(
                value, request.getPrecision(), request.getRoundingMode(), request.getNotation());
    }
}
