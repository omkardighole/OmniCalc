package com.mintues.conv.minutes_converter.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.mintues.conv.minutes_converter.controller.AiController;
import com.mintues.conv.minutes_converter.exception.AiExceptionHandler;
import com.mintues.conv.minutes_converter.exception.AiExceptionHandler.AiRateLimitException;
import com.mintues.conv.minutes_converter.exception.InvalidConversionException;
import com.mintues.conv.minutes_converter.model.ChatResponse;
import java.net.SocketTimeoutException;
import java.util.function.Consumer;
import org.junit.jupiter.api.Test;
import org.springframework.ai.chat.client.ChatClient;
import org.springframework.ai.chat.memory.ChatMemory;
import org.springframework.ai.chat.memory.InMemoryChatMemoryRepository;
import org.springframework.ai.chat.memory.MessageWindowChatMemory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.web.client.ResourceAccessException;

@SpringBootTest
class OmniAiTest {

    @Autowired
    private OmniAiToolsService toolsService;

    @Test
    void unitConversionToolsDelegateToRealJavaServices() {
        String tempResult = toolsService.convertUnits("TEMPERATURE", "100", "F", "C", "", "2", "HALF_UP");
        assertThat(tempResult)
                .contains("37.78 °C")
                .contains("Formula:");

        String heightResult = toolsService.convertFeetAndInches("5", "8", "cm", "2");
        assertThat(heightResult)
                .contains("68 in")
                .contains("172.72 cm");

        String areaResult = toolsService.calculateArea("2", "ha", "acre", "4");
        assertThat(areaResult).contains("4.9421 acre");

        String volumeResult = toolsService.calculateVolume("1", "ukgal", "l", "4");
        assertThat(volumeResult).contains("4.5461 l");

        String pctResult = toolsService.calculatePercentage("3/4", "FRAC", "PCT", "2");
        assertThat(pctResult).contains("75.00%");

        String catalog = toolsService.getAvailableConversions();
        assertThat(catalog).contains("EMI Calculator").contains("LENGTH").contains("CURRENCY");
    }

    @Test
    void calculatorToolsDelegateToRealJavaServices() {
        String emi = toolsService.calculateEMI("100000", "12", "1", "YEARS", "2", "HALF_UP");
        assertThat(emi)
                .contains("Monthly EMI: 8884.88")
                .contains("Formula: EMI =");

        String sip = toolsService.calculateSIP("10000", "12", "1", "YEARS", "2");
        assertThat(sip)
                .contains("128093.28")
                .containsIgnoringCase("not guaranteed");

        String gst = toolsService.calculateGST("50000", "18", "EXCLUSIVE", "INTRA_STATE", "2");
        assertThat(gst)
                .contains("59000.00")
                .contains("4500.00 / 4500.00");

        String discount = toolsService.calculateDiscount("1000", "20, 10", "2");
        assertThat(discount).contains("720.00");

        String age = toolsService.calculateAge("2003-05-07", "2026-05-07");
        assertThat(age).contains("23 years, 0 months, 0 days");

        String dateDiff = toolsService.calculateDateDifference("DIFF", "2026-12-07", "2026-12-14", "0", "0", "0", true);
        assertThat(dateDiff).contains("Working Days (Mon–Fri): 5 days");

        String bmi = toolsService.calculateBMI("175", "0", "CM", "70", "KG", "2");
        assertThat(bmi).contains("22.86").contains("Normal weight");

        String elec = toolsService.calculateElectricityCost("Heater", "1.5", "KW", "8", "1", "0", "2");
        assertThat(elec).contains("12.00 kWh");
    }

    @Test
    void toolsHandleMissingParamsAndInvalidInputsWithoutInventingResults() {
        String missingEmi = toolsService.calculateEMI("", "9", "5", "YEARS", "2", "HALF_UP");
        assertThat(missingEmi).startsWith("TOOL_ERROR:").contains("Loan amount is required");

        String incompatibleUnits = toolsService.convertUnits("LENGTH", "10", "m", "kg", "", "2", "HALF_UP");
        assertThat(incompatibleUnits).startsWith("TOOL_ERROR:").contains("Unsupported length unit");

        String negativeLoan = toolsService.calculateEMI("-5000", "9", "5", "YEARS", "2", "HALF_UP");
        assertThat(negativeLoan).startsWith("TOOL_ERROR:");
    }

    @Test
    @SuppressWarnings("unchecked")
    void aiAssistantUsesMockedChatClientExecutesJavaToolAndTracksSession() {
        ChatClient mockClient = mock(ChatClient.class);
        ChatClient.ChatClientRequestSpec requestSpec = mock(ChatClient.ChatClientRequestSpec.class);
        ChatClient.CallResponseSpec callSpec = mock(ChatClient.CallResponseSpec.class);
        ChatMemory memory = MessageWindowChatMemory.builder()
                .chatMemoryRepository(new InMemoryChatMemoryRepository())
                .maxMessages(10)
                .build();

        when(mockClient.prompt()).thenReturn(requestSpec);
        when(requestSpec.user(any(String.class))).thenReturn(requestSpec);
        when(requestSpec.advisors(any(Consumer.class))).thenReturn(requestSpec);
        when(requestSpec.call()).thenReturn(callSpec);
        when(callSpec.content()).thenAnswer(invocation -> {
            // Simulate Spring AI invoking the Java @Tool during the turn
            String javaResult = toolsService.convertUnits("LENGTH", "100", "km", "mi", "", "2", "HALF_UP");
            assertThat(javaResult).contains("62.14 mi");
            return "100 km equals 62.14 mi (calculated via LengthConversionService).";
        });

        AiAssistantService service = new AiAssistantService(
                mockClient, memory, toolsService, true, "sk-test-valid-key", 30);

        ChatResponse response = service.chat("Convert 100 km to miles", "session-1");
        assertThat(response.providerAvailable()).isTrue();
        assertThat(response.aiGenerated()).isTrue();
        assertThat(response.usedTools()).containsExactly("convertUnits");
        assertThat(response.reply()).contains("62.14 mi");

        // Follow-up turn uses same session conversation
        ChatResponse followUp = service.chat("Now convert 200", "session-1");
        assertThat(followUp.aiGenerated()).isTrue();

        service.clearHistory("session-1");
        assertThat(memory.get("session-1")).isEmpty();
    }

    @Test
    void aiAssistantGracefullyDegradesWhenApiKeyMissingAndValidatesInputs() {
        ChatClient mockClient = mock(ChatClient.class);
        ChatMemory memory = MessageWindowChatMemory.builder()
                .chatMemoryRepository(new InMemoryChatMemoryRepository())
                .maxMessages(10)
                .build();

        AiAssistantService unavailableService = new AiAssistantService(
                mockClient, memory, toolsService, true, "not-configured", 30);

        ChatResponse res = unavailableService.chat("Convert 10 km to miles", "s1");
        assertThat(res.providerAvailable()).isFalse();
        assertThat(res.aiGenerated()).isFalse();
        assertThat(res.reply()).contains("AI_API_KEY");
        verify(mockClient, never()).prompt();

        assertThatThrownBy(() -> unavailableService.chat("   ", "s1"))
                .isInstanceOf(InvalidConversionException.class);
        assertThatThrownBy(() -> unavailableService.chat("x".repeat(1001), "s1"))
                .isInstanceOf(InvalidConversionException.class);
    }

    @Test
    @SuppressWarnings("unchecked")
    void aiExceptionHandlerHandlesTimeoutAndRateLimitCleanly() throws Exception {
        ChatClient mockClient = mock(ChatClient.class);
        ChatClient.ChatClientRequestSpec requestSpec = mock(ChatClient.ChatClientRequestSpec.class);
        ChatMemory memory = MessageWindowChatMemory.builder()
                .chatMemoryRepository(new InMemoryChatMemoryRepository())
                .maxMessages(10)
                .build();

        when(mockClient.prompt()).thenReturn(requestSpec);
        when(requestSpec.user(any(String.class))).thenReturn(requestSpec);
        when(requestSpec.advisors(any(Consumer.class))).thenReturn(requestSpec);
        when(requestSpec.call()).thenThrow(new ResourceAccessException("Read timed out", new SocketTimeoutException()));

        AiAssistantService timeoutService = new AiAssistantService(
                mockClient, memory, toolsService, true, "sk-test-key", 2);

        MockMvc mvc = MockMvcBuilders.standaloneSetup(new AiController(timeoutService))
                .setControllerAdvice(new AiExceptionHandler())
                .build();

        mvc.perform(post("/api/ai/chat")
                        .accept(MediaType.APPLICATION_JSON)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"message\": \"Hello\"}"))
                .andExpect(status().isGatewayTimeout())
                .andExpect(jsonPath("$.error").value("Omni AI timed out while contacting the AI provider. Please try again."));

        // 3rd request within minute hits rate limit (maxRequestsPerMinute = 2)
        assertThatThrownBy(() -> timeoutService.chat("Hello again", "rate-session"))
                .isInstanceOf(ResourceAccessException.class);
        assertThatThrownBy(() -> timeoutService.chat("Second", "rate-session"))
                .isInstanceOf(ResourceAccessException.class);
        assertThatThrownBy(() -> timeoutService.chat("Third", "rate-session"))
                .isInstanceOf(AiRateLimitException.class);
    }
}
