package com.mintues.conv.minutes_converter.controller;

import com.mintues.conv.minutes_converter.enums.CalculatorType;
import com.mintues.conv.minutes_converter.enums.RoundingModeOption;
import com.mintues.conv.minutes_converter.exception.InvalidConversionException;
import com.mintues.conv.minutes_converter.model.CalculatorRequest;
import com.mintues.conv.minutes_converter.model.CalculatorRequest.ApplianceInput;
import com.mintues.conv.minutes_converter.model.CalculatorResult;
import com.mintues.conv.minutes_converter.service.AgeCalculatorService;
import com.mintues.conv.minutes_converter.service.BmiCalculatorService;
import com.mintues.conv.minutes_converter.service.DateCalculatorService;
import com.mintues.conv.minutes_converter.service.DiscountCalculatorService;
import com.mintues.conv.minutes_converter.service.ElectricityCalculatorService;
import com.mintues.conv.minutes_converter.service.EmiCalculatorService;
import com.mintues.conv.minutes_converter.service.GstCalculatorService;
import com.mintues.conv.minutes_converter.service.SipCalculatorService;
import java.time.LocalDate;
import java.util.List;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.ModelAttribute;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;

/**
 * Spring MVC controller handling all 8 special-purpose calculators.
 */
@Controller
public class CalculatorController {

    private final EmiCalculatorService emiService;
    private final SipCalculatorService sipService;
    private final GstCalculatorService gstService;
    private final DiscountCalculatorService discountService;
    private final AgeCalculatorService ageService;
    private final DateCalculatorService dateService;
    private final BmiCalculatorService bmiService;
    private final ElectricityCalculatorService electricityService;

    public CalculatorController(
            EmiCalculatorService emiService,
            SipCalculatorService sipService,
            GstCalculatorService gstService,
            DiscountCalculatorService discountService,
            AgeCalculatorService ageService,
            DateCalculatorService dateService,
            BmiCalculatorService bmiService,
            ElectricityCalculatorService electricityService) {
        this.emiService = emiService;
        this.sipService = sipService;
        this.gstService = gstService;
        this.discountService = discountService;
        this.ageService = ageService;
        this.dateService = dateService;
        this.bmiService = bmiService;
        this.electricityService = electricityService;
    }

    @GetMapping("/calculator/{slug}")
    public String showCalculator(@PathVariable("slug") String slug, Model model) {
        CalculatorType type = CalculatorType.fromSlug(slug);
        CalculatorRequest request = createDefaultRequest(type);
        prepareModel(type, request, model);
        return "calculator";
    }

    @PostMapping("/calculator/{slug}")
    public String calculate(
            @PathVariable("slug") String slug,
            @ModelAttribute("calculatorRequest") CalculatorRequest request,
            Model model) {
        CalculatorType type = CalculatorType.fromSlug(slug);
        if (type == CalculatorType.ELECTRICITY
                && (request.getAppliances() == null || request.getAppliances().isEmpty())) {
            request.setAppliances(List.of(new ApplianceInput("", "", "W", "")));
        }
        prepareModel(type, request, model);

        try {
            CalculatorResult result = execute(type, request);
            model.addAttribute("result", result);
        } catch (InvalidConversionException ex) {
            model.addAttribute("error", ex.getMessage());
        } catch (ArithmeticException ex) {
            model.addAttribute("error", "Calculation overflow or division error: " + ex.getMessage());
        }
        return "calculator";
    }

    private CalculatorRequest createDefaultRequest(CalculatorType type) {
        CalculatorRequest req = new CalculatorRequest();
        if (type == CalculatorType.AGE || type == CalculatorType.DATE) {
            req.setEndDate(LocalDate.now().toString());
        } else if (type == CalculatorType.ELECTRICITY) {
            req.getAppliances().add(new ApplianceInput("Ceiling Fan", "75", "W", "8"));
            req.getAppliances().add(new ApplianceInput("Refrigerator", "150", "W", "24"));
        }
        return req;
    }

    private void prepareModel(CalculatorType type, CalculatorRequest request, Model model) {
        model.addAttribute("calculatorType", type);
        model.addAttribute("calculators", CalculatorType.values());
        model.addAttribute("roundingModes", RoundingModeOption.values());
        model.addAttribute("calculatorRequest", request);
    }

    private CalculatorResult execute(CalculatorType type, CalculatorRequest request) {
        return switch (type) {
            case EMI -> emiService.calculate(request);
            case SIP -> sipService.calculate(request);
            case GST -> gstService.calculate(request);
            case DISCOUNT -> discountService.calculate(request);
            case AGE -> ageService.calculate(request);
            case DATE -> dateService.calculate(request);
            case BMI -> bmiService.calculate(request);
            case ELECTRICITY -> electricityService.calculate(request);
        };
    }
}
