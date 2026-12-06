package com.mintues.conv.minutes_converter.controller;

import com.mintues.conv.minutes_converter.enums.CalculatorType;
import com.mintues.conv.minutes_converter.enums.ConversionCategory;
import com.mintues.conv.minutes_converter.enums.RoundingModeOption;
import com.mintues.conv.minutes_converter.exception.InvalidConversionException;
import com.mintues.conv.minutes_converter.model.ConversionRequest;
import com.mintues.conv.minutes_converter.model.UnitOption;
import com.mintues.conv.minutes_converter.model.UniversalConversionResult;
import com.mintues.conv.minutes_converter.service.AreaConversionService;
import com.mintues.conv.minutes_converter.service.CurrencyConversionService;
import com.mintues.conv.minutes_converter.service.DataCsService;
import com.mintues.conv.minutes_converter.service.DataStorageService;
import com.mintues.conv.minutes_converter.service.EnergyConversionService;
import com.mintues.conv.minutes_converter.service.FuelConversionService;
import com.mintues.conv.minutes_converter.service.LengthConversionService;
import com.mintues.conv.minutes_converter.service.MathematicsService;
import com.mintues.conv.minutes_converter.service.NumberSystemService;
import com.mintues.conv.minutes_converter.service.OtherConversionService;
import com.mintues.conv.minutes_converter.service.PressureConversionService;
import com.mintues.conv.minutes_converter.service.SpeedConversionService;
import com.mintues.conv.minutes_converter.service.TemperatureConversionService;
import com.mintues.conv.minutes_converter.service.TimeConversionService;
import com.mintues.conv.minutes_converter.service.VolumeConversionService;
import com.mintues.conv.minutes_converter.service.WeightConversionService;
import java.util.List;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.ModelAttribute;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;

/**
 * Main Spring MVC controller for the Universal Converter home page and all 16 conversion categories.
 */
@Controller
public class ConverterController {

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

    public ConverterController(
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
            OtherConversionService otherService) {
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
    }

    @GetMapping("/")
    public String home(Model model) {
        model.addAttribute("categories", ConversionCategory.values());
        model.addAttribute("calculators", CalculatorType.values());
        return "index";
    }

    @GetMapping("/converter/{slug}")
    public String showCategory(@PathVariable("slug") String slug, Model model) {
        ConversionCategory category = ConversionCategory.fromSlug(slug);
        List<UnitOption> units = getUnitsForCategory(category);
        ConversionRequest request = new ConversionRequest();
        if (units.size() >= 2) {
            request.setSourceUnit(units.get(0).code());
            request.setTargetUnit(units.get(1).code());
        } else if (!units.isEmpty()) {
            request.setSourceUnit(units.get(0).code());
            request.setTargetUnit(units.get(0).code());
        }
        prepareCategoryModel(category, units, request, model);
        return "converter";
    }

    @PostMapping("/converter/{slug}")
    public String convertCategory(
            @PathVariable("slug") String slug,
            @ModelAttribute ConversionRequest request,
            Model model) {
        ConversionCategory category = ConversionCategory.fromSlug(slug);
        List<UnitOption> units = getUnitsForCategory(category);
        prepareCategoryModel(category, units, request, model);

        try {
            UniversalConversionResult result = executeConversion(category, request);
            model.addAttribute("result", result);
        } catch (InvalidConversionException ex) {
            model.addAttribute("error", ex.getMessage());
        }
        return "converter";
    }

    private void prepareCategoryModel(
            ConversionCategory category,
            List<UnitOption> units,
            ConversionRequest request,
            Model model) {
        model.addAttribute("category", category);
        model.addAttribute("categories", ConversionCategory.values());
        model.addAttribute("units", units);
        model.addAttribute("roundingModes", RoundingModeOption.values());
        model.addAttribute("categoryReady", !units.isEmpty());
        model.addAttribute("conversionRequest", request);
    }

    private List<UnitOption> getUnitsForCategory(ConversionCategory category) {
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

    private UniversalConversionResult executeConversion(ConversionCategory category, ConversionRequest request) {
        return switch (category) {
            case TIME -> timeService.convert(request);
            case LENGTH -> lengthService.convert(request);
            case WEIGHT -> weightService.convert(request);
            case TEMPERATURE -> temperatureService.convert(request);
            case AREA -> areaService.convert(request);
            case VOLUME -> volumeService.convert(request);
            case SPEED -> speedService.convert(request);
            case DIGITAL_STORAGE -> dataStorageService.convert(request);
            case NUMBER_SYSTEM -> numberSystemService.convert(request);
            case DATA_CS -> dataCsService.convert(request);
            case CURRENCY -> currencyService.convert(request);
            case MATHEMATICS -> mathematicsService.convert(request);
            case ENERGY_POWER -> energyService.convert(request);
            case PRESSURE -> pressureService.convert(request);
            case FUEL -> fuelService.convert(request);
            case OTHER -> otherService.convert(request);
        };
    }
}
