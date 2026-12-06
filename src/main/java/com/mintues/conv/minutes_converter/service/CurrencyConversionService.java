package com.mintues.conv.minutes_converter.service;

import com.mintues.conv.minutes_converter.enums.ConversionCategory;
import com.mintues.conv.minutes_converter.exception.InvalidConversionException;
import com.mintues.conv.minutes_converter.model.ConversionRequest;
import com.mintues.conv.minutes_converter.model.UnitOption;
import com.mintues.conv.minutes_converter.model.UniversalConversionResult;
import java.math.BigDecimal;
import java.util.List;
import java.util.Map;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientException;

/**
 * Handles Currency conversions (Category K) using live exchange rates from an external API
 * and BigDecimal precision.
 */
@Service
public class CurrencyConversionService {

    private static final List<UnitOption> UNITS = List.of(
            new UnitOption("INR", "Indian Rupee (INR)"),
            new UnitOption("USD", "US Dollar (USD)"),
            new UnitOption("EUR", "Euro (EUR)"),
            new UnitOption("GBP", "British Pound (GBP)"),
            new UnitOption("AED", "UAE Dirham (AED)"),
            new UnitOption("JPY", "Japanese Yen (JPY)"),
            new UnitOption("CAD", "Canadian Dollar (CAD)"),
            new UnitOption("AUD", "Australian Dollar (AUD)"),
            new UnitOption("SGD", "Singapore Dollar (SGD)")
    );

    private final RestClient restClient;
    private final String apiBaseUrl;

    @Autowired
    public CurrencyConversionService(
            @Value("${app.currency.api-url:https://open.er-api.com/v6/latest}") String apiBaseUrl) {
        this(RestClient.builder().build(), apiBaseUrl);
    }

    CurrencyConversionService(RestClient restClient, String apiBaseUrl) {
        this.restClient = restClient;
        this.apiBaseUrl = apiBaseUrl;
    }

    public record ExchangeRateResponse(
            String result,
            String time_last_update_utc,
            Map<String, BigDecimal> rates) {
    }

    public List<UnitOption> getUnits() {
        return UNITS;
    }

    public UniversalConversionResult convert(ConversionRequest request) {
        String source = ConversionUtils.requireNonBlank(request.getSourceUnit(), "Source currency");
        String target = ConversionUtils.requireNonBlank(request.getTargetUnit(), "Target currency");

        if (!isSupported(source) || !isSupported(target)) {
            throw new InvalidConversionException("Unsupported currency code.");
        }

        BigDecimal amount = ConversionUtils.requireNonNegative(
                ConversionUtils.parseDecimal(request.getValue(), "Amount"),
                "Amount");

        if (source.equals(target)) {
            String sameFormatted = ConversionUtils.formatWithSettings(
                    amount,
                    "AUTO".equalsIgnoreCase(request.getPrecision()) ? "2" : request.getPrecision(),
                    request.getRoundingMode(),
                    request.getNotation());
            return new UniversalConversionResult(
                    ConversionCategory.CURRENCY.getDisplayName(),
                    amount.toPlainString(),
                    source,
                    target,
                    sameFormatted + " " + target,
                    "Same source and target currency (rate: 1.00).",
                    target + " = " + source + " × 1",
                    "1.00",
                    amount.toPlainString() + " × 1 = " + sameFormatted + " " + target);
        }

        ExchangeRateResponse apiResponse = fetchRates(source);
        BigDecimal rate = apiResponse.rates().get(target);
        if (rate == null) {
            throw new InvalidConversionException("Exchange rate unavailable for " + source + " → " + target + ".");
        }

        BigDecimal converted = amount.multiply(rate, ConversionUtils.PRECISION);
        String formattedConverted = ConversionUtils.formatWithSettings(
                converted,
                "AUTO".equalsIgnoreCase(request.getPrecision()) ? "2" : request.getPrecision(),
                request.getRoundingMode(),
                request.getNotation());
        String rateDate = apiResponse.time_last_update_utc() != null
                ? apiResponse.time_last_update_utc()
                : "Latest available";

        String rateString = rate.stripTrailingZeros().toPlainString();
        String note = String.format(
                "1 %s = %s %s | Updated: %s | Source: open.er-api.com",
                source, rateString, target, rateDate);

        return new UniversalConversionResult(
                ConversionCategory.CURRENCY.getDisplayName(),
                amount.toPlainString(),
                source,
                target,
                formattedConverted + " " + target,
                note,
                target + " = " + source + " × Exchange Rate",
                rateString,
                amount.toPlainString() + " × " + rateString + " = " + formattedConverted + " " + target);
    }

    private ExchangeRateResponse fetchRates(String baseCurrency) {
        try {
            ExchangeRateResponse response = restClient.get()
                    .uri(apiBaseUrl + "/{base}", baseCurrency)
                    .retrieve()
                    .body(ExchangeRateResponse.class);

            if (response == null || !"success".equalsIgnoreCase(response.result()) || response.rates() == null) {
                throw new InvalidConversionException("Exchange rate API returned an invalid response.");
            }
            return response;
        } catch (RestClientException ex) {
            throw new InvalidConversionException(
                    "Unable to fetch live exchange rates right now. Please check your internet connection and try again.",
                    ex);
        }
    }

    private boolean isSupported(String code) {
        return UNITS.stream().anyMatch(unit -> unit.code().equals(code));
    }
}
