package com.mintues.conv.minutes_converter.service;

import com.mintues.conv.minutes_converter.enums.CalculatorType;
import com.mintues.conv.minutes_converter.enums.ConversionCategory;
import com.mintues.conv.minutes_converter.exception.InvalidConversionException;
import com.mintues.conv.minutes_converter.model.CalculatorRequest;
import com.mintues.conv.minutes_converter.model.CalculatorRequest.ApplianceInput;
import com.mintues.conv.minutes_converter.model.CalculatorResult;
import com.mintues.conv.minutes_converter.model.ConversionRequest;
import com.mintues.conv.minutes_converter.model.UnitOption;
import com.mintues.conv.minutes_converter.model.UniversalConversionResult;
import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.List;
import java.util.stream.Collectors;
import org.springframework.ai.tool.annotation.Tool;
import org.springframework.ai.tool.annotation.ToolParam;
import org.springframework.stereotype.Service;

/**
 * Exposes existing Java conversion and calculator services to Spring AI via @Tool methods.
 * Guarantees all actual arithmetic comes from the application's validated Java services.
 */
@Service
public class OmniAiToolsService {

    private final ThreadLocal<List<String>> turnTools = ThreadLocal.withInitial(ArrayList::new);

    private final TimeConversionService timeService;
    private final LengthConversionService lengthService;
    private final WeightConversionService weightService;
    private final TemperatureConversionService temperatureService;
    private final AreaConversionService areaService;
    private final VolumeConversionService volumeService;
    private final SpeedConversionService speedService;
    private final DataStorageService dataStorageService;
    private final NumberSystemService numberSystemService;
    private final DataCsService dataCsService;
    private final CurrencyConversionService currencyService;
    private final MathematicsService mathematicsService;
    private final EnergyConversionService energyService;
    private final PressureConversionService pressureService;
    private final FuelConversionService fuelService;
    private final OtherConversionService otherService;

    private final EmiCalculatorService emiService;
    private final SipCalculatorService sipService;
    private final GstCalculatorService gstService;
    private final DiscountCalculatorService discountService;
    private final AgeCalculatorService ageService;
    private final DateCalculatorService dateService;
    private final BmiCalculatorService bmiService;
    private final ElectricityCalculatorService electricityService;
    private final DeveloperFileService developerFileService;
    private final BinaryAvailabilityService binaryAvailabilityService;

    public OmniAiToolsService(
            TimeConversionService timeService,
            LengthConversionService lengthService,
            WeightConversionService weightService,
            TemperatureConversionService temperatureService,
            AreaConversionService areaService,
            VolumeConversionService volumeService,
            SpeedConversionService speedService,
            DataStorageService dataStorageService,
            NumberSystemService numberSystemService,
            DataCsService dataCsService,
            CurrencyConversionService currencyService,
            MathematicsService mathematicsService,
            EnergyConversionService energyService,
            PressureConversionService pressureService,
            FuelConversionService fuelService,
            OtherConversionService otherService,
            EmiCalculatorService emiService,
            SipCalculatorService sipService,
            GstCalculatorService gstService,
            DiscountCalculatorService discountService,
            AgeCalculatorService ageService,
            DateCalculatorService dateService,
            BmiCalculatorService bmiService,
            ElectricityCalculatorService electricityService,
            DeveloperFileService developerFileService,
            BinaryAvailabilityService binaryAvailabilityService) {
        this.timeService = timeService;
        this.lengthService = lengthService;
        this.weightService = weightService;
        this.temperatureService = temperatureService;
        this.areaService = areaService;
        this.volumeService = volumeService;
        this.speedService = speedService;
        this.dataStorageService = dataStorageService;
        this.numberSystemService = numberSystemService;
        this.dataCsService = dataCsService;
        this.currencyService = currencyService;
        this.mathematicsService = mathematicsService;
        this.energyService = energyService;
        this.pressureService = pressureService;
        this.fuelService = fuelService;
        this.otherService = otherService;
        this.emiService = emiService;
        this.sipService = sipService;
        this.gstService = gstService;
        this.discountService = discountService;
        this.ageService = ageService;
        this.dateService = dateService;
        this.bmiService = bmiService;
        this.electricityService = electricityService;
        this.developerFileService = developerFileService;
        this.binaryAvailabilityService = binaryAvailabilityService;
    }

    public void startTracking() {
        turnTools.get().clear();
    }

    public List<String> finishTracking() {
        List<String> executed = List.copyOf(turnTools.get());
        turnTools.remove();
        return executed;
    }

    private void recordTool(String name) {
        List<String> list = turnTools.get();
        if (!list.contains(name)) {
            list.add(name);
        }
    }

    @Tool(description = "Convert a value between units in any supported category: TIME, LENGTH, WEIGHT, TEMPERATURE, AREA, VOLUME, SPEED, DIGITAL_STORAGE, NUMBER_SYSTEM, DATA_CS, CURRENCY, MATHEMATICS, ENERGY_POWER, PRESSURE, FUEL, OTHER.")
    public String convertUnits(
            @ToolParam(description = "Category name or slug, e.g. LENGTH, TEMPERATURE, WEIGHT, TIME, CURRENCY, DIGITAL_STORAGE") String category,
            @ToolParam(description = "Input value to convert as string (for compound feet+inches use convertHeightFeetInches)") String value,
            @ToolParam(description = "Source unit code (e.g. km, F, kg, min, USD, MB, MiB)") String sourceUnit,
            @ToolParam(description = "Target unit code (e.g. mi, C, lb, h, INR, GB)") String targetUnit,
            @ToolParam(description = "Optional secondary value (only for DURATION, FUEL_COST, or DIST_EFF), else empty", required = false) String secondaryValue,
            @ToolParam(description = "Decimal precision: AUTO, 2, 4, 6, 8, or 10", required = false) String precision,
            @ToolParam(description = "Rounding mode: HALF_UP, HALF_EVEN, UP, DOWN, CEILING, FLOOR", required = false) String roundingMode) {
        recordTool("convertUnits");
        try {
            ConversionCategory cat = resolveCategory(category);
            ConversionRequest req = new ConversionRequest();
            req.setValue(value == null ? "" : value);
            req.setSecondaryValue(secondaryValue == null ? "" : secondaryValue);
            req.setSourceUnit(sourceUnit == null ? "" : sourceUnit);
            req.setTargetUnit(targetUnit == null ? "" : targetUnit);
            req.setPrecision(isBlank(precision) ? "AUTO" : precision);
            req.setRoundingMode(isBlank(roundingMode) ? "HALF_UP" : roundingMode);

            UniversalConversionResult res = dispatchConversion(cat, req);
            return formatConversionForAi(res, req.getPrecision(), req.getRoundingMode());
        } catch (InvalidConversionException ex) {
            return "TOOL_ERROR: " + ex.getMessage();
        }
    }

    @Tool(description = "Convert a compound feet and inches height/length (e.g. 5 feet 8 inches) into a target length unit such as cm, m, or in.")
    public String convertFeetAndInches(
            @ToolParam(description = "Feet part (non-negative number)") String feet,
            @ToolParam(description = "Inches part (non-negative number)") String inches,
            @ToolParam(description = "Target length unit code: cm, m, mm, km, in, ft, yd, mi", required = false) String targetUnit,
            @ToolParam(description = "Decimal precision: AUTO, 2, 4, 6, 8, or 10", required = false) String precision) {
        recordTool("convertUnits");
        try {
            BigDecimal ft = ConversionUtils.requireNonNegative(ConversionUtils.parseDecimal(feet, "Feet"), "Feet");
            BigDecimal in = ConversionUtils.requireNonNegative(
                    isBlank(inches) ? BigDecimal.ZERO : ConversionUtils.parseDecimal(inches, "Inches"), "Inches");
            BigDecimal totalInches = ft.multiply(new BigDecimal("12"), ConversionUtils.PRECISION).add(in);

            ConversionRequest req = new ConversionRequest();
            req.setValue(totalInches.stripTrailingZeros().toPlainString());
            req.setSourceUnit("in");
            req.setTargetUnit(isBlank(targetUnit) ? "cm" : targetUnit);
            req.setPrecision(isBlank(precision) ? "AUTO" : precision);

            UniversalConversionResult res = lengthService.convert(req);
            return String.format(
                    "Input: %s ft %s in (= %s in)\n%s",
                    ft.stripTrailingZeros().toPlainString(),
                    in.stripTrailingZeros().toPlainString(),
                    totalInches.stripTrailingZeros().toPlainString(),
                    formatConversionForAi(res, req.getPrecision(), req.getRoundingMode()));
        } catch (InvalidConversionException ex) {
            return "TOOL_ERROR: " + ex.getMessage();
        }
    }

    @Tool(description = "Convert Area measurements (sqm, sqft, sqkm, sqmi, acre, ha, guntha, sqyd, sqin, bigha, are).")
    public String calculateArea(
            @ToolParam(description = "Area value") String value,
            @ToolParam(description = "Source area unit code (e.g. sqm, acre, ha, guntha, bigha)") String sourceUnit,
            @ToolParam(description = "Target area unit code (e.g. sqft, ha, acre, sqm)") String targetUnit,
            @ToolParam(description = "Decimal precision: AUTO, 2, 4, 6, 8, 10", required = false) String precision) {
        recordTool("calculateArea");
        return convertUnits("AREA", value, sourceUnit, targetUnit, "", precision, "HALF_UP");
    }

    @Tool(description = "Convert Volume measurements (ml, cc, l, kl, gal, ukgal, cup, tbsp, tsp, m3, ft3).")
    public String calculateVolume(
            @ToolParam(description = "Volume value") String value,
            @ToolParam(description = "Source volume unit code (e.g. l, gal, ukgal, ml, m3)") String sourceUnit,
            @ToolParam(description = "Target volume unit code") String targetUnit,
            @ToolParam(description = "Decimal precision: AUTO, 2, 4, 6, 8, 10", required = false) String precision) {
        recordTool("calculateVolume");
        return convertUnits("VOLUME", value, sourceUnit, targetUnit, "", precision, "HALF_UP");
    }

    @Tool(description = "Perform Mathematics conversions (FRAC, DEC, PCT, RATIO, SCI, BIN_FRAC, DEG, RAD), including percentage/fraction/ratio calculations.")
    public String calculatePercentage(
            @ToolParam(description = "Input value (e.g. '3/4', '0.75', '3:4', '75')") String value,
            @ToolParam(description = "Source format: FRAC, DEC, PCT, RATIO, SCI, BIN_FRAC, DEG, RAD") String sourceFormat,
            @ToolParam(description = "Target format: PCT, DEC, FRAC, RATIO, SCI, DEG, RAD") String targetFormat,
            @ToolParam(description = "Decimal precision: AUTO, 2, 4, 6, 8, 10", required = false) String precision) {
        recordTool("calculatePercentage");
        return convertUnits("MATHEMATICS", value, sourceFormat, targetFormat, "", precision, "HALF_UP");
    }

    @Tool(description = "Calculate reducing-balance loan EMI, total interest payable, and total repayment. Require principal, annual interest rate, and tenure.")
    public String calculateEMI(
            @ToolParam(description = "Loan principal amount (> 0)") String principal,
            @ToolParam(description = "Annual interest rate in percent (>= 0, e.g. 9 for 9%)") String annualInterestRate,
            @ToolParam(description = "Loan duration number (> 0)") String tenure,
            @ToolParam(description = "Tenure unit: YEARS or MONTHS", required = false) String tenureUnit,
            @ToolParam(description = "Decimal precision: 2, 4, 6, 8, 10, AUTO", required = false) String precision,
            @ToolParam(description = "Rounding mode: HALF_UP, HALF_EVEN, UP, DOWN, CEILING, FLOOR", required = false) String roundingMode) {
        recordTool("calculateEMI");
        try {
            CalculatorRequest req = new CalculatorRequest();
            req.setPrincipal(nullToEmpty(principal));
            req.setAnnualRate(nullToEmpty(annualInterestRate));
            req.setTenure(nullToEmpty(tenure));
            req.setTenureUnit(isBlank(tenureUnit) ? "YEARS" : tenureUnit);
            req.setPrecision(isBlank(precision) ? "2" : precision);
            req.setRoundingMode(isBlank(roundingMode) ? "HALF_UP" : roundingMode);
            return formatCalculatorForAi(emiService.calculate(req), req.getPrecision(), req.getRoundingMode());
        } catch (InvalidConversionException | ArithmeticException ex) {
            return "TOOL_ERROR: " + ex.getMessage();
        }
    }

    @Tool(description = "Calculate SIP (Systematic Investment Plan) estimated future value, total invested amount, and estimated returns.")
    public String calculateSIP(
            @ToolParam(description = "Monthly investment amount (> 0)") String monthlyInvestment,
            @ToolParam(description = "Expected annual return rate in percent (>= 0)") String expectedAnnualReturnRate,
            @ToolParam(description = "Investment duration number (> 0)") String duration,
            @ToolParam(description = "Duration unit: YEARS or MONTHS", required = false) String durationUnit,
            @ToolParam(description = "Decimal precision: 2, 4, 6, 8, 10, AUTO", required = false) String precision) {
        recordTool("calculateSIP");
        try {
            CalculatorRequest req = new CalculatorRequest();
            req.setPrincipal(nullToEmpty(monthlyInvestment));
            req.setAnnualRate(nullToEmpty(expectedAnnualReturnRate));
            req.setTenure(nullToEmpty(duration));
            req.setTenureUnit(isBlank(durationUnit) ? "YEARS" : durationUnit);
            req.setPrecision(isBlank(precision) ? "2" : precision);
            return formatCalculatorForAi(sipService.calculate(req), req.getPrecision(), req.getRoundingMode());
        } catch (InvalidConversionException | ArithmeticException ex) {
            return "TOOL_ERROR: " + ex.getMessage();
        }
    }

    @Tool(description = "Calculate GST (exclusive or inclusive) with CGST, SGST, and IGST breakdown.")
    public String calculateGST(
            @ToolParam(description = "Product or service amount (>= 0)") String amount,
            @ToolParam(description = "GST rate percent (e.g. 0, 5, 12, 18, 28, or custom like 14.5)") String gstRate,
            @ToolParam(description = "EXCLUSIVE or INCLUSIVE", required = false) String gstType,
            @ToolParam(description = "INTRA_STATE (CGST+SGST) or INTER_STATE (IGST)", required = false) String transactionType,
            @ToolParam(description = "Decimal precision: 2, 4, 6, 8, 10, AUTO", required = false) String precision) {
        recordTool("calculateGST");
        try {
            CalculatorRequest req = new CalculatorRequest();
            req.setAmount(nullToEmpty(amount));
            req.setGstRate("CUSTOM");
            req.setCustomGstRate(nullToEmpty(gstRate));
            req.setGstType(isBlank(gstType) ? "EXCLUSIVE" : gstType);
            req.setTransactionType(isBlank(transactionType) ? "INTRA_STATE" : transactionType);
            req.setPrecision(isBlank(precision) ? "2" : precision);
            return formatCalculatorForAi(gstService.calculate(req), req.getPrecision(), req.getRoundingMode());
        } catch (InvalidConversionException ex) {
            return "TOOL_ERROR: " + ex.getMessage();
        }
    }

    @Tool(description = "Calculate single or sequential multiple discounts, final selling price, and total savings.")
    public String calculateDiscount(
            @ToolParam(description = "Original price (>= 0)") String originalPrice,
            @ToolParam(description = "Single or comma-separated discount percentages, e.g. '20' or '20, 10'") String discountRates,
            @ToolParam(description = "Decimal precision: 2, 4, 6, 8, 10, AUTO", required = false) String precision) {
        recordTool("calculateDiscount");
        try {
            CalculatorRequest req = new CalculatorRequest();
            req.setOriginalPrice(nullToEmpty(originalPrice));
            req.setDiscountRates(nullToEmpty(discountRates));
            req.setPrecision(isBlank(precision) ? "2" : precision);
            return formatCalculatorForAi(discountService.calculate(req), req.getPrecision(), req.getRoundingMode());
        } catch (InvalidConversionException ex) {
            return "TOOL_ERROR: " + ex.getMessage();
        }
    }

    @Tool(description = "Calculate exact age in years, months, days, total days lived, and next birthday countdown.")
    public String calculateAge(
            @ToolParam(description = "Birth date in ISO YYYY-MM-DD format (e.g. 2003-05-07)") String birthDateIso,
            @ToolParam(description = "Optional reference date in YYYY-MM-DD format (defaults to today)", required = false) String referenceDateIso) {
        recordTool("calculateAge");
        try {
            CalculatorRequest req = new CalculatorRequest();
            req.setStartDate(nullToEmpty(birthDateIso));
            req.setEndDate(nullToEmpty(referenceDateIso));
            return formatCalculatorForAi(ageService.calculate(req), "N/A", "N/A");
        } catch (InvalidConversionException ex) {
            return "TOOL_ERROR: " + ex.getMessage();
        }
    }

    @Tool(description = "Calculate date difference (including working days) or add/subtract years, months, and days from a date.")
    public String calculateDateDifference(
            @ToolParam(description = "Operation: DIFF, ADD, or SUBTRACT") String operation,
            @ToolParam(description = "Start date in YYYY-MM-DD format") String startDateIso,
            @ToolParam(description = "End date in YYYY-MM-DD format (required for DIFF)", required = false) String endDateIso,
            @ToolParam(description = "Years to add/subtract (default 0)", required = false) String addYears,
            @ToolParam(description = "Months to add/subtract (default 0)", required = false) String addMonths,
            @ToolParam(description = "Days to add/subtract (default 0)", required = false) String addDays,
            @ToolParam(description = "Whether to exclude weekends when counting working days (default true)", required = false) Boolean excludeWeekends) {
        recordTool("calculateDateDifference");
        try {
            CalculatorRequest req = new CalculatorRequest();
            req.setDateOperation(isBlank(operation) ? "DIFF" : operation);
            req.setStartDate(nullToEmpty(startDateIso));
            req.setEndDate(nullToEmpty(endDateIso));
            req.setAddYears(isBlank(addYears) ? "0" : addYears);
            req.setAddMonths(isBlank(addMonths) ? "0" : addMonths);
            req.setAddDays(isBlank(addDays) ? "0" : addDays);
            req.setExcludeWeekends(excludeWeekends == null || excludeWeekends);
            return formatCalculatorForAi(dateService.calculate(req), "N/A", "N/A");
        } catch (InvalidConversionException ex) {
            return "TOOL_ERROR: " + ex.getMessage();
        }
    }

    @Tool(description = "Calculate adult Body Mass Index (BMI) and category from height (cm or ft/in) and weight (kg or lb).")
    public String calculateBMI(
            @ToolParam(description = "Height in cm (or feet when heightUnit='FT_IN')") String heightPrimary,
            @ToolParam(description = "Inches when heightUnit='FT_IN', else 0", required = false) String heightInches,
            @ToolParam(description = "CM or FT_IN", required = false) String heightUnit,
            @ToolParam(description = "Weight value") String weightValue,
            @ToolParam(description = "KG or LB", required = false) String weightUnit,
            @ToolParam(description = "Decimal precision: 2, 4, 6, 8, 10, AUTO", required = false) String precision) {
        recordTool("calculateBMI");
        try {
            CalculatorRequest req = new CalculatorRequest();
            req.setHeightPrimary(nullToEmpty(heightPrimary));
            req.setHeightInches(isBlank(heightInches) ? "0" : heightInches);
            req.setHeightUnit(isBlank(heightUnit) ? "CM" : heightUnit);
            req.setWeightValue(nullToEmpty(weightValue));
            req.setWeightUnit(isBlank(weightUnit) ? "KG" : weightUnit);
            req.setPrecision(isBlank(precision) ? "2" : precision);
            return formatCalculatorForAi(bmiService.calculate(req), req.getPrecision(), req.getRoundingMode());
        } catch (InvalidConversionException ex) {
            return "TOOL_ERROR: " + ex.getMessage();
        }
    }

    @Tool(description = "Calculate electricity consumption in kWh and estimated electricity bill for an appliance.")
    public String calculateElectricityCost(
            @ToolParam(description = "Appliance name, e.g. Heater", required = false) String applianceName,
            @ToolParam(description = "Power rating (> 0)") String power,
            @ToolParam(description = "Power unit: W or KW", required = false) String powerUnit,
            @ToolParam(description = "Daily usage in hours (0 to 24)") String hoursPerDay,
            @ToolParam(description = "Number of days (default 1)", required = false) String days,
            @ToolParam(description = "Tariff cost per kWh (default 0 if only kWh needed)", required = false) String tariffPerKwh,
            @ToolParam(description = "Decimal precision: 2, 4, 6, 8, 10, AUTO", required = false) String precision) {
        recordTool("calculateElectricityCost");
        try {
            CalculatorRequest req = new CalculatorRequest();
            req.setBillingDays(isBlank(days) ? "1" : days);
            req.setTariffPerKwh(isBlank(tariffPerKwh) ? "0" : tariffPerKwh);
            req.setPrecision(isBlank(precision) ? "2" : precision);
            req.setAppliances(List.of(new ApplianceInput(
                    isBlank(applianceName) ? "Appliance" : applianceName,
                    nullToEmpty(power),
                    isBlank(powerUnit) ? "W" : powerUnit,
                    nullToEmpty(hoursPerDay))));
            return formatCalculatorForAi(electricityService.calculate(req), req.getPrecision(), req.getRoundingMode());
        } catch (InvalidConversionException ex) {
            return "TOOL_ERROR: " + ex.getMessage();
        }
    }

    @Tool(description = "List all available unit conversion categories, their supported unit codes, and all 8 special-purpose calculators.")
    public String getAvailableConversions() {
        recordTool("getAvailableConversions");
        StringBuilder sb = new StringBuilder("Available Calculators:\n");
        for (CalculatorType calc : CalculatorType.values()) {
            sb.append("- ").append(calc.getDisplayName()).append(": ").append(calc.getDescription()).append("\n");
        }
        sb.append("\nAvailable Conversion Categories & Unit Codes:\n");
        for (ConversionCategory cat : ConversionCategory.values()) {
            String codes = getUnits(cat).stream().map(UnitOption::code).collect(Collectors.joining(", "));
            sb.append("- ").append(cat.name()).append(" (").append(cat.getDisplayName()).append("): ").append(codes).append("\n");
        }
        return sb.toString();
    }

    @Tool(description = "Recommend the best File Studio tool or format for a user's document/image/media/archive request and check whether optional host binaries (FFmpeg, LibreOffice, Tesseract) are available.")
    public String recommendFileStudioOperation(
            @ToolParam(description = "What the user wants to do with a file, e.g. 'compress image', 'merge PDFs', 'convert Excel to CSV'") String userGoal,
            @ToolParam(description = "Source file extension if known, e.g. pdf, png, xlsx, mp4", required = false) String fileExtension) {
        recordTool("recommendFileStudioOperation");
        BinaryAvailabilityService.Capabilities caps = binaryAvailabilityService.getCapabilities();
        return String.format(
                "File Studio Recommendation for '%s' (source: %s):\n"
                        + "- Open /file-studio to upload files securely (private files are never sent to external AI).\n"
                        + "- Available pure-Java modules: Image Converter (JPG/PNG/WEBP/BMP/TIFF/GIF), PDF Document Studio (18 tools + conversions), Documents (DOCX/ODT/RTF/TXT/HTML/PDF), Spreadsheets (XLS/XLSX/CSV/TSV/ODS/JSON), Presentations (PPTX -> PNG/JPG/PDF/HTML/TXT), Archives (ZIP/TAR/GZIP/7Z), and Developer Formats (JSON/XML/YAML/MD/SQL/Base64).\n"
                        + "- Host optional binaries: FFmpeg=%s, LibreOffice=%s, Tesseract OCR=%s.\n"
                        + "- Note: Always ask the user for confirmation before destructive operations like removing PDF pages or clearing uploaded session files.",
                userGoal,
                isBlank(fileExtension) ? "unspecified" : fileExtension,
                caps.ffmpegAvailable(),
                caps.libreOfficeAvailable(),
                caps.tesseractAvailable());
    }

    @Tool(description = "Transform developer text using Java DeveloperFileService (JSON_TO_XML, XML_TO_JSON, JSON_TO_YAML, YAML_TO_JSON, JSON_TO_CSV, CSV_TO_JSON, MD_TO_HTML, HTML_TO_MD, JSON_FORMAT, JSON_MINIFY, SQL_FORMAT, BASE64_ENCODE, BASE64_DECODE, URL_ENCODE, URL_DECODE).")
    public String transformDeveloperData(
            @ToolParam(description = "Input text to transform") String inputText,
            @ToolParam(description = "Operation name, e.g. JSON_TO_YAML, SQL_FORMAT, BASE64_ENCODE") String operation) {
        recordTool("transformDeveloperData");
        try {
            return developerFileService.transformText(inputText, operation).get("output");
        } catch (com.mintues.conv.minutes_converter.exception.FileConversionException ex) {
            return "TOOL_ERROR: " + ex.getMessage();
        }
    }

    private ConversionCategory resolveCategory(String raw) {
        String key = ConversionUtils.requireNonBlank(raw, "Category").toUpperCase();
        for (ConversionCategory cat : ConversionCategory.values()) {
            if (cat.name().equalsIgnoreCase(key) || cat.getSlug().equalsIgnoreCase(key)) {
                return cat;
            }
        }
        throw new InvalidConversionException("Unknown conversion category: " + raw);
    }

    private List<UnitOption> getUnits(ConversionCategory category) {
        return switch (category) {
            case TIME -> timeService.getUnits();
            case LENGTH -> lengthService.getUnits();
            case WEIGHT -> weightService.getUnits();
            case TEMPERATURE -> temperatureService.getUnits();
            case AREA -> areaService.getUnits();
            case VOLUME -> volumeService.getUnits();
            case SPEED -> speedService.getUnits();
            case DIGITAL_STORAGE -> dataStorageService.getUnits();
            case NUMBER_SYSTEM -> numberSystemService.getUnits();
            case DATA_CS -> dataCsService.getUnits();
            case CURRENCY -> currencyService.getUnits();
            case MATHEMATICS -> mathematicsService.getUnits();
            case ENERGY_POWER -> energyService.getUnits();
            case PRESSURE -> pressureService.getUnits();
            case FUEL -> fuelService.getUnits();
            case OTHER -> otherService.getUnits();
        };
    }

    private UniversalConversionResult dispatchConversion(ConversionCategory category, ConversionRequest req) {
        return switch (category) {
            case TIME -> timeService.convert(req);
            case LENGTH -> lengthService.convert(req);
            case WEIGHT -> weightService.convert(req);
            case TEMPERATURE -> temperatureService.convert(req);
            case AREA -> areaService.convert(req);
            case VOLUME -> volumeService.convert(req);
            case SPEED -> speedService.convert(req);
            case DIGITAL_STORAGE -> dataStorageService.convert(req);
            case NUMBER_SYSTEM -> numberSystemService.convert(req);
            case DATA_CS -> dataCsService.convert(req);
            case CURRENCY -> currencyService.convert(req);
            case MATHEMATICS -> mathematicsService.convert(req);
            case ENERGY_POWER -> energyService.convert(req);
            case PRESSURE -> pressureService.convert(req);
            case FUEL -> fuelService.convert(req);
            case OTHER -> otherService.convert(req);
        };
    }

    private String formatConversionForAi(UniversalConversionResult res, String precision, String roundingMode) {
        return String.format(
                "Type: %s\nOriginal Input: %s %s\nTarget Unit: %s\nFormula: %s\nFactor: %s\nCalculation: %s\nResult: %s\nPrecision/Rounding: %s / %s\nNotes: %s",
                res.categoryName(),
                res.inputValue(),
                res.sourceUnit(),
                res.targetUnit(),
                nullToEmpty(res.formula()),
                nullToEmpty(res.factorDisplay()),
                nullToEmpty(res.calculationSteps()),
                res.formattedResult(),
                precision,
                roundingMode,
                nullToEmpty(res.note()));
    }

    private String formatCalculatorForAi(CalculatorResult res, String precision, String roundingMode) {
        StringBuilder sb = new StringBuilder();
        sb.append("Calculator: ").append(res.calculatorTitle()).append("\n");
        sb.append(res.primaryLabel()).append(": ").append(res.primaryValue()).append("\n");
        for (CalculatorResult.MetricItem m : res.metrics()) {
            sb.append("- ").append(m.label()).append(": ").append(m.value()).append("\n");
        }
        if (!isBlank(res.formula())) {
            sb.append("Formula: ").append(res.formula()).append("\n");
        }
        if (!isBlank(res.calculationSteps())) {
            sb.append("Substituted Values & Steps: ").append(res.calculationSteps()).append("\n");
        }
        sb.append("Precision/Rounding: ").append(precision).append(" / ").append(roundingMode).append("\n");
        if (!isBlank(res.disclaimer())) {
            sb.append("Note: ").append(res.disclaimer());
        }
        return sb.toString();
    }

    private boolean isBlank(String val) {
        return val == null || val.trim().isEmpty();
    }

    private String nullToEmpty(String val) {
        return val == null ? "" : val;
    }
}
