package com.mintues.conv.minutes_converter.model;

import java.util.ArrayList;
import java.util.List;

/**
 * Form-backing DTO capturing inputs for all 8 special-purpose calculators plus global precision settings.
 */
public class CalculatorRequest {

    // Global Accuracy & Reliability settings
    private String precision = "2";
    private String roundingMode = "HALF_UP";
    private String notation = "STANDARD";

    // EMI & SIP
    private String principal = "";
    private String annualRate = "";
    private String tenure = "";
    private String tenureUnit = "YEARS";

    // GST
    private String amount = "";
    private String gstRate = "18";
    private String customGstRate = "";
    private String gstType = "EXCLUSIVE";
    private String transactionType = "INTRA_STATE";

    // Discount
    private String originalPrice = "";
    private String discountRates = "";

    // Age & Date
    private String startDate = "";
    private String endDate = "";
    private String dateOperation = "DIFF";
    private String addYears = "0";
    private String addMonths = "0";
    private String addDays = "0";
    private boolean excludeWeekends = true;

    // BMI
    private String heightUnit = "CM";
    private String heightPrimary = "";
    private String heightInches = "0";
    private String weightUnit = "KG";
    private String weightValue = "";

    // Electricity
    private String tariffPerKwh = "";
    private String billingDays = "30";
    private List<ApplianceInput> appliances = new ArrayList<>();

    public static class ApplianceInput {
        private String name = "";
        private String power = "";
        private String powerUnit = "W";
        private String hoursPerDay = "";

        public ApplianceInput() {
        }

        public ApplianceInput(String name, String power, String powerUnit, String hoursPerDay) {
            this.name = name;
            this.power = power;
            this.powerUnit = powerUnit;
            this.hoursPerDay = hoursPerDay;
        }

        public String getName() {
            return name;
        }

        public void setName(String name) {
            this.name = name;
        }

        public String getPower() {
            return power;
        }

        public void setPower(String power) {
            this.power = power;
        }

        public String getPowerUnit() {
            return powerUnit;
        }

        public void setPowerUnit(String powerUnit) {
            this.powerUnit = powerUnit;
        }

        public String getHoursPerDay() {
            return hoursPerDay;
        }

        public void setHoursPerDay(String hoursPerDay) {
            this.hoursPerDay = hoursPerDay;
        }
    }

    public String getPrecision() {
        return precision;
    }

    public void setPrecision(String precision) {
        this.precision = precision;
    }

    public String getRoundingMode() {
        return roundingMode;
    }

    public void setRoundingMode(String roundingMode) {
        this.roundingMode = roundingMode;
    }

    public String getNotation() {
        return notation;
    }

    public void setNotation(String notation) {
        this.notation = notation;
    }

    public String getPrincipal() {
        return principal;
    }

    public void setPrincipal(String principal) {
        this.principal = principal;
    }

    public String getAnnualRate() {
        return annualRate;
    }

    public void setAnnualRate(String annualRate) {
        this.annualRate = annualRate;
    }

    public String getTenure() {
        return tenure;
    }

    public void setTenure(String tenure) {
        this.tenure = tenure;
    }

    public String getTenureUnit() {
        return tenureUnit;
    }

    public void setTenureUnit(String tenureUnit) {
        this.tenureUnit = tenureUnit;
    }

    public String getAmount() {
        return amount;
    }

    public void setAmount(String amount) {
        this.amount = amount;
    }

    public String getGstRate() {
        return gstRate;
    }

    public void setGstRate(String gstRate) {
        this.gstRate = gstRate;
    }

    public String getCustomGstRate() {
        return customGstRate;
    }

    public void setCustomGstRate(String customGstRate) {
        this.customGstRate = customGstRate;
    }

    public String getGstType() {
        return gstType;
    }

    public void setGstType(String gstType) {
        this.gstType = gstType;
    }

    public String getTransactionType() {
        return transactionType;
    }

    public void setTransactionType(String transactionType) {
        this.transactionType = transactionType;
    }

    public String getOriginalPrice() {
        return originalPrice;
    }

    public void setOriginalPrice(String originalPrice) {
        this.originalPrice = originalPrice;
    }

    public String getDiscountRates() {
        return discountRates;
    }

    public void setDiscountRates(String discountRates) {
        this.discountRates = discountRates;
    }

    public String getStartDate() {
        return startDate;
    }

    public void setStartDate(String startDate) {
        this.startDate = startDate;
    }

    public String getEndDate() {
        return endDate;
    }

    public void setEndDate(String endDate) {
        this.endDate = endDate;
    }

    public String getDateOperation() {
        return dateOperation;
    }

    public void setDateOperation(String dateOperation) {
        this.dateOperation = dateOperation;
    }

    public String getAddYears() {
        return addYears;
    }

    public void setAddYears(String addYears) {
        this.addYears = addYears;
    }

    public String getAddMonths() {
        return addMonths;
    }

    public void setAddMonths(String addMonths) {
        this.addMonths = addMonths;
    }

    public String getAddDays() {
        return addDays;
    }

    public void setAddDays(String addDays) {
        this.addDays = addDays;
    }

    public boolean isExcludeWeekends() {
        return excludeWeekends;
    }

    public void setExcludeWeekends(boolean excludeWeekends) {
        this.excludeWeekends = excludeWeekends;
    }

    public String getHeightUnit() {
        return heightUnit;
    }

    public void setHeightUnit(String heightUnit) {
        this.heightUnit = heightUnit;
    }

    public String getHeightPrimary() {
        return heightPrimary;
    }

    public void setHeightPrimary(String heightPrimary) {
        this.heightPrimary = heightPrimary;
    }

    public String getHeightInches() {
        return heightInches;
    }

    public void setHeightInches(String heightInches) {
        this.heightInches = heightInches;
    }

    public String getWeightUnit() {
        return weightUnit;
    }

    public void setWeightUnit(String weightUnit) {
        this.weightUnit = weightUnit;
    }

    public String getWeightValue() {
        return weightValue;
    }

    public void setWeightValue(String weightValue) {
        this.weightValue = weightValue;
    }

    public String getTariffPerKwh() {
        return tariffPerKwh;
    }

    public void setTariffPerKwh(String tariffPerKwh) {
        this.tariffPerKwh = tariffPerKwh;
    }

    public String getBillingDays() {
        return billingDays;
    }

    public void setBillingDays(String billingDays) {
        this.billingDays = billingDays;
    }

    public List<ApplianceInput> getAppliances() {
        return appliances;
    }

    public void setAppliances(List<ApplianceInput> appliances) {
        this.appliances = appliances;
    }
}
