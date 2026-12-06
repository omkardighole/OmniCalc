package com.mintues.conv.minutes_converter.controller;

import static org.hamcrest.Matchers.containsString;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.web.servlet.MockMvc;

@SpringBootTest
@AutoConfigureMockMvc
class WebControllersSmokeTest {

    @Autowired
    private MockMvc mockMvc;

    @Test
    void homePageRendersConvertersAndCalculators() throws Exception {
        mockMvc.perform(get("/"))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("Calculators")))
                .andExpect(content().string(containsString("Conversion Categories")))
                .andExpect(content().string(containsString("EMI Calculator")))
                .andExpect(content().string(containsString("Omni AI")));
    }

    @Test
    void aiChatPageRenders() throws Exception {
        mockMvc.perform(get("/ai"))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("Omni AI")))
                .andExpect(content().string(containsString("Clear Chat")));

        mockMvc.perform(post("/api/ai/chat")
                        .contentType(org.springframework.http.MediaType.APPLICATION_JSON)
                        .content("{\"message\": \"Hello Omni AI\"}"))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("AI_API_KEY")));
    }

    @Test
    void converterPageComputesWithFormulaAndPrecision() throws Exception {
        mockMvc.perform(post("/converter/length")
                        .param("value", "5")
                        .param("sourceUnit", "km")
                        .param("targetUnit", "m")
                        .param("precision", "2")
                        .param("roundingMode", "HALF_UP")
                        .param("notation", "STANDARD"))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("5000.00 m")))
                .andExpect(content().string(containsString("Formula:")));
    }

    @Test
    void calculatorPageComputesEmiWithChart() throws Exception {
        mockMvc.perform(post("/calculator/emi")
                        .param("principal", "100000")
                        .param("annualRate", "12")
                        .param("tenure", "12")
                        .param("tenureUnit", "MONTHS")
                        .param("precision", "2")
                        .param("roundingMode", "HALF_UP")
                        .param("notation", "STANDARD"))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("8884.88")))
                .andExpect(content().string(containsString("Principal vs Total Interest")));
    }

    @Test
    void invalidCategoryRendersFriendlyBadRequestErrorPage() throws Exception {
        mockMvc.perform(get("/converter/does-not-exist"))
                .andExpect(status().isBadRequest())
                .andExpect(content().string(containsString("Invalid Conversion Request")));
    }
}
