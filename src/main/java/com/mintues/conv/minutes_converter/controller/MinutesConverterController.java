package com.mintues.conv.minutes_converter.controller;

import com.mintues.conv.minutes_converter.model.ConversionResult;
import com.mintues.conv.minutes_converter.service.MinutesConversionService;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestParam;

/**
 * Web MVC controller serving the Thymeleaf minutes-to-years converter UI.
 */
@Controller
public class MinutesConverterController {

    private final MinutesConversionService conversionService;

    public MinutesConverterController(MinutesConversionService conversionService) {
        this.conversionService = conversionService;
    }

    @GetMapping("/minutes")
    public String index(@RequestParam(name = "minutes", required = false) String minutes, Model model) {
        if (minutes != null) {
            populateConversionModel(minutes, model);
        } else {
            model.addAttribute("minutesInput", "");
        }
        return "minutes";
    }

    @PostMapping("/minutes/convert")
    public String convert(@RequestParam(name = "minutes", defaultValue = "") String minutes, Model model) {
        populateConversionModel(minutes, model);
        return "minutes";
    }

    private void populateConversionModel(String rawMinutes, Model model) {
        String trimmed = rawMinutes == null ? "" : rawMinutes.trim();
        model.addAttribute("minutesInput", trimmed);

        if (trimmed.isEmpty()) {
            model.addAttribute("error", "Please enter a value in minutes.");
            return;
        }

        try {
            long parsedMinutes = Long.parseLong(trimmed);
            ConversionResult result = conversionService.convert(parsedMinutes);
            model.addAttribute("result", result);
        } catch (NumberFormatException ex) {
            model.addAttribute("error", "Please enter a valid whole number within 64-bit integer range.");
        } catch (IllegalArgumentException ex) {
            model.addAttribute("error", ex.getMessage());
        }
    }
}
