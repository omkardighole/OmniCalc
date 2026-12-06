package com.mintues.conv.minutes_converter.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.requestTo;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withServerError;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withSuccess;

import com.mintues.conv.minutes_converter.exception.InvalidConversionException;
import com.mintues.conv.minutes_converter.model.ConversionRequest;
import com.mintues.conv.minutes_converter.model.UniversalConversionResult;
import org.junit.jupiter.api.Test;
import org.springframework.http.MediaType;
import org.springframework.test.web.client.MockRestServiceServer;
import org.springframework.web.client.RestClient;

class UniversalConversionServicesTest {

    private static ConversionRequest req(String value, String source, String target) {
        ConversionRequest r = new ConversionRequest();
        r.setValue(value);
        r.setSourceUnit(source);
        r.setTargetUnit(target);
        return r;
    }

    private static ConversionRequest req2(String value, String secondary, String source, String target) {
        ConversionRequest r = req(value, source, target);
        r.setSecondaryValue(secondary);
        return r;
    }

    @Test
    void timeConversionsAndDurationWork() {
        TimeConversionService service = new TimeConversionService(new MinutesConversionService());

        assertThat(service.convert(req("120", "min", "h")).formattedResult()).isEqualTo("2 h");
        assertThat(service.convert(req("525600", "MINUTES_YMD", "MINUTES_YMD")).formattedResult())
                .isEqualTo("1 YEARS 0 MONTHS 0 DAYS");
        assertThat(service.convert(req("02:30 PM", "TIME_12", "TIME_24")).formattedResult()).isEqualTo("14:30");
        assertThat(service.convert(req2("09:30", "17:45", "DURATION", "DURATION")).formattedResult())
                .isEqualTo("8 hours 15 minutes (495 total minutes)");
    }

    @Test
    void lengthWeightAndTemperatureWork() {
        LengthConversionService length = new LengthConversionService();
        assertThat(length.convert(req("1", "ft", "in")).formattedResult()).isEqualTo("12 in");

        WeightConversionService weight = new WeightConversionService();
        assertThat(weight.convert(req("1", "lb", "oz")).formattedResult()).isEqualTo("16 oz");

        TemperatureConversionService temp = new TemperatureConversionService();
        assertThat(temp.convert(req("100", "C", "F")).formattedResult()).isEqualTo("212 °F");
        assertThatThrownBy(() -> temp.convert(req("-1", "K", "C")))
                .isInstanceOf(InvalidConversionException.class);
    }

    @Test
    void areaVolumeAndSpeedWork() {
        AreaConversionService area = new AreaConversionService();
        assertThat(area.convert(req("1", "ha", "are")).formattedResult()).isEqualTo("100 are");

        VolumeConversionService volume = new VolumeConversionService();
        assertThat(volume.convert(req("2", "l", "ml")).formattedResult()).isEqualTo("2000 ml");

        SpeedConversionService speed = new SpeedConversionService();
        assertThat(speed.convert(req("36", "kmh", "mps")).formattedResult()).isEqualTo("10 mps");
    }

    @Test
    void digitalStorageNumberSystemAndDataCsWork() {
        DataStorageService storage = new DataStorageService();
        assertThat(storage.convert(req("1", "KiB", "B")).formattedResult()).isEqualTo("1024 B");
        assertThat(storage.convert(req("80", "Mbps", "MBps")).formattedResult()).isEqualTo("10 MBps");

        NumberSystemService numbers = new NumberSystemService();
        assertThat(numbers.convert(req("255", "DEC", "HEX")).formattedResult()).isEqualTo("FF");
        assertThat(numbers.convert(req("1994", "DEC", "ROMAN")).formattedResult()).isEqualTo("MCMXCIV");

        DataCsService dataCs = new DataCsService();
        assertThat(dataCs.convert(req("255, 87, 51", "RGB", "HEX_COLOR")).formattedResult()).isEqualTo("#FF5733");
        assertThat(dataCs.convert(req("42", "DEC_BCD", "BCD")).formattedResult()).isEqualTo("0100 0010");
    }

    @Test
    void currencyUsesExternalApiAndHandlesFailure() {
        RestClient.Builder builder = RestClient.builder();
        MockRestServiceServer server = MockRestServiceServer.bindTo(builder).build();
        CurrencyConversionService service = new CurrencyConversionService(
                builder.build(), "https://open.er-api.com/v6/latest");

        String json = "{\"result\":\"success\",\"time_last_update_utc\":\"Sun, 06 Dec 2026 00:00:00 +0000\",\"rates\":{\"INR\":84.50}}";
        server.expect(requestTo("https://open.er-api.com/v6/latest/USD"))
                .andRespond(withSuccess(json, MediaType.APPLICATION_JSON));
        server.expect(requestTo("https://open.er-api.com/v6/latest/EUR"))
                .andRespond(withServerError());

        UniversalConversionResult result = service.convert(req("10", "USD", "INR"));
        assertThat(result.formattedResult()).isEqualTo("845.00 INR");
        assertThat(result.note()).contains("open.er-api.com");

        assertThatThrownBy(() -> service.convert(req("10", "EUR", "USD")))
                .isInstanceOf(InvalidConversionException.class);
        server.verify();
    }

    @Test
    void mathEnergyPressureFuelAndOtherWork() {
        MathematicsService math = new MathematicsService();
        assertThat(math.convert(req("3/4", "FRAC", "PCT")).formattedResult()).isEqualTo("75%");
        assertThat(math.convert(req("101.101", "BIN_FRAC", "DEC")).formattedResult()).isEqualTo("5.625");
        assertThatThrownBy(() -> math.convert(req("5/0", "FRAC", "DEC")))
                .isInstanceOf(InvalidConversionException.class);

        EnergyConversionService energy = new EnergyConversionService();
        assertThat(energy.convert(req("1", "kcal", "J")).formattedResult()).isEqualTo("4184 J");

        PressureConversionService pressure = new PressureConversionService();
        assertThat(pressure.convert(req("1", "bar", "kPa")).formattedResult()).isEqualTo("100 kPa");

        FuelConversionService fuel = new FuelConversionService();
        assertThat(fuel.convert(req("10", "KML", "L100KM")).formattedResult()).isEqualTo("10 L100KM");
        assertThat(fuel.convert(req2("40", "100", "FUEL_COST", "FUEL_COST")).formattedResult()).isEqualTo("4000.00");

        OtherConversionService other = new OtherConversionService();
        assertThat(other.convert(req("1", "GHz", "MHz")).formattedResult()).isEqualTo("1000 MHz");
        assertThat(other.convert(req("A4", "PAPER_ISO", "PAPER_ISO")).formattedResult())
                .contains("210 × 297 mm");
    }

    @Test
    void accuracyFeaturesPrecisionRoundingScientificNotationAndRegionalUnitsWork() {
        LengthConversionService length = new LengthConversionService();
        ConversionRequest kmToMi = req("5", "km", "mi");
        kmToMi.setPrecision("4");
        kmToMi.setRoundingMode("HALF_EVEN");
        UniversalConversionResult res = length.convert(kmToMi);
        assertThat(res.formattedResult()).isEqualTo("3.1069 mi");
        assertThat(res.formula()).contains("mi = km ×");
        assertThat(res.calculationSteps()).contains("5 ×");

        // Rounding UP vs DOWN
        kmToMi.setPrecision("2");
        kmToMi.setRoundingMode("UP");
        assertThat(length.convert(kmToMi).formattedResult()).isEqualTo("3.11 mi");
        kmToMi.setRoundingMode("DOWN");
        assertThat(length.convert(kmToMi).formattedResult()).isEqualTo("3.10 mi");

        // Scientific notation toggle
        ConversionRequest sciReq = req("5", "km", "mm");
        sciReq.setPrecision("2");
        sciReq.setNotation("SCIENTIFIC");
        assertThat(length.convert(sciReq).formattedResult()).isEqualTo("5.00E6 mm");

        // Regional US Gallon vs UK Imperial Gallon
        VolumeConversionService volume = new VolumeConversionService();
        assertThat(volume.convert(req("1", "ukgal", "l")).formattedResult()).isEqualTo("4.54609 l");
        assertThat(volume.convert(req("1", "gal", "l")).formattedResult()).isEqualTo("3.78541178 l");

        // Extreme overflow exponent rejection
        assertThatThrownBy(() -> length.convert(req("1e9999", "m", "km")))
                .isInstanceOf(InvalidConversionException.class);
    }
}
