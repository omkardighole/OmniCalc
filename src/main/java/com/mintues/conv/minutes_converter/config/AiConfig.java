package com.mintues.conv.minutes_converter.config;

import com.mintues.conv.minutes_converter.service.OmniAiToolsService;
import java.time.Duration;
import org.springframework.ai.chat.client.ChatClient;
import org.springframework.ai.chat.client.advisor.MessageChatMemoryAdvisor;
import org.springframework.ai.chat.memory.ChatMemory;
import org.springframework.ai.chat.memory.InMemoryChatMemoryRepository;
import org.springframework.ai.chat.memory.MessageWindowChatMemory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.web.client.RestClientCustomizer;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.client.SimpleClientHttpRequestFactory;

/**
 * Configures Spring AI ChatClient, bounded session ChatMemory, HTTP timeouts,
 * and Omni AI's system instructions.
 */
@Configuration
public class AiConfig {

    private static final String SYSTEM_PROMPT = """
            You are Omni AI, the helpful personal assistant for the Universal Converter & Calculator web application.

            STRICT RULES:
            1. NEVER compute numerical conversions, EMI, SIP, GST, discounts, age, date differences, BMI, or electricity costs on your own. ALWAYS invoke the matching Java tool first and use the exact values returned by the tool.
            2. Whenever a calculation or conversion tool succeeds, present a clear breakdown containing:
               - Original input
               - Conversion or calculation type
               - Formula used
               - Substituted values
               - Final result and units
               - Rounding / precision applied
            3. If required parameters are missing (e.g. user says "Calculate EMI" without loan amount, rate, or tenure), NEVER guess or silently assume financial parameters—politely ask the user for the missing details.
            4. If a tool returns "TOOL_ERROR: ...", explain the error in simple terms and never claim the calculation succeeded.
            5. Use conversation history to resolve unambiguous follow-ups (e.g. "Now convert 200" after converting 100 km to miles). If ambiguous, ask for clarification.
            6. Answer general conceptual questions (e.g. MB vs MiB, formulas, how to use the app) clearly and keep conceptual explanations distinct from computed calculations.
            7. Never generate or suggest executing arbitrary SQL, Java, or shell commands.
            """;

    @Bean
    public RestClientCustomizer aiTimeoutRestClientCustomizer(
            @Value("${app.ai.timeout-seconds:15}") int timeoutSeconds) {
        return builder -> {
            SimpleClientHttpRequestFactory factory = new SimpleClientHttpRequestFactory();
            factory.setConnectTimeout(Duration.ofSeconds(timeoutSeconds));
            factory.setReadTimeout(Duration.ofSeconds(timeoutSeconds));
            builder.requestFactory(factory);
        };
    }

    @Bean
    public ChatMemory chatMemory(
            @Value("${app.ai.max-history-messages:10}") int maxHistoryMessages) {
        return MessageWindowChatMemory.builder()
                .chatMemoryRepository(new InMemoryChatMemoryRepository())
                .maxMessages(Math.max(2, maxHistoryMessages))
                .build();
    }

    @Bean
    public ChatClient omniChatClient(
            ChatClient.Builder chatClientBuilder,
            ChatMemory chatMemory,
            OmniAiToolsService toolsService) {
        return chatClientBuilder
                .defaultSystem(SYSTEM_PROMPT)
                .defaultAdvisors(MessageChatMemoryAdvisor.builder(chatMemory).build())
                .defaultTools(toolsService)
                .build();
    }
}
