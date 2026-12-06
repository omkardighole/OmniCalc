package com.mintues.conv.minutes_converter.service;

import com.mintues.conv.minutes_converter.exception.AiExceptionHandler.AiRateLimitException;
import com.mintues.conv.minutes_converter.exception.InvalidConversionException;
import com.mintues.conv.minutes_converter.model.ChatResponse;
import java.time.Instant;
import java.util.ArrayDeque;
import java.util.Deque;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import org.springframework.ai.chat.client.ChatClient;
import org.springframework.ai.chat.memory.ChatMemory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.web.client.HttpClientErrorException;
import org.springframework.web.client.ResourceAccessException;
import org.springframework.web.client.RestClientException;

/**
 * Coordinates Omni AI chat turns, bounded session memory, input/rate validation,
 * and graceful degradation when no AI provider key is configured or the API fails.
 */
@Service
public class AiAssistantService {

    private static final int MAX_MESSAGE_LENGTH = 1000;
    private static final String PLACEHOLDER_KEY = "not-configured";

    private final ChatClient chatClient;
    private final ChatMemory chatMemory;
    private final OmniAiToolsService toolsService;
    private final boolean aiEnabled;
    private final String apiKey;
    private final int maxRequestsPerMinute;

    private final Map<String, Deque<Long>> requestTimestamps = new ConcurrentHashMap<>();

    public AiAssistantService(
            ChatClient omniChatClient,
            ChatMemory chatMemory,
            OmniAiToolsService toolsService,
            @Value("${app.ai.enabled:true}") boolean aiEnabled,
            @Value("${spring.ai.google.genai.api-key:not-configured}") String apiKey,
            @Value("${app.ai.max-requests-per-minute:30}") int maxRequestsPerMinute) {
        this.chatClient = omniChatClient;
        this.chatMemory = chatMemory;
        this.toolsService = toolsService;
        this.aiEnabled = aiEnabled;
        this.apiKey = apiKey;
        this.maxRequestsPerMinute = Math.max(1, maxRequestsPerMinute);
    }

    public boolean isProviderAvailable() {
        return aiEnabled
                && apiKey != null
                && !apiKey.trim().isEmpty()
                && !PLACEHOLDER_KEY.equalsIgnoreCase(apiKey.trim());
    }

    public ChatResponse chat(String rawMessage, String sessionId) {
        String message = validateMessage(rawMessage);
        String conversationId = (sessionId == null || sessionId.isBlank()) ? "default" : sessionId;

        enforceRateLimit(conversationId);

        if (!isProviderAvailable()) {
            return new ChatResponse(
                    "Omni AI is currently unavailable because no AI API key (AI_API_KEY) is configured. "
                            + "All 16 unit converters and 8 calculators remain fully functional from the dashboard.",
                    List.of(),
                    false,
                    false);
        }

        toolsService.startTracking();
        try {
            String reply = chatClient.prompt()
                    .user(message)
                    .advisors(advisor -> advisor.param(ChatMemory.CONVERSATION_ID, conversationId))
                    .call()
                    .content();

            List<String> executedTools = toolsService.finishTracking();
            String safeReply = (reply == null || reply.isBlank())
                    ? "I could not generate a response. Please rephrase your question."
                    : reply;

            return new ChatResponse(safeReply, executedTools, true, true);
        } catch (HttpClientErrorException.TooManyRequests ex) {
            toolsService.finishTracking();
            return new ChatResponse(
                    "The AI provider rate limit was reached. Please wait a moment and try again, or use the calculators directly.",
                    List.of(),
                    false,
                    false);
        } catch (ResourceAccessException ex) {
            toolsService.finishTracking();
            throw ex;
        } catch (RestClientException ex) {
            toolsService.finishTracking();
            throw ex;
        } catch (RuntimeException ex) {
            toolsService.finishTracking();
            if (isTimeoutCause(ex)) {
                throw new ResourceAccessException("AI provider request timed out", new java.io.IOException(ex));
            }
            return new ChatResponse(
                    "Omni AI could not reach the AI model provider right now. Your converters and calculators are unaffected.",
                    List.of(),
                    false,
                    false);
        }
    }

    public void clearHistory(String sessionId) {
        if (sessionId != null && !sessionId.isBlank()) {
            chatMemory.clear(sessionId);
        }
    }

    private String validateMessage(String rawMessage) {
        if (rawMessage == null || rawMessage.trim().isEmpty()) {
            throw new InvalidConversionException("Please enter a message for Omni AI.");
        }
        String trimmed = rawMessage.trim();
        if (trimmed.length() > MAX_MESSAGE_LENGTH) {
            throw new InvalidConversionException(
                    "Message is too long (maximum " + MAX_MESSAGE_LENGTH + " characters).");
        }
        return trimmed;
    }

    private void enforceRateLimit(String sessionId) {
        long now = Instant.now().toEpochMilli();
        long cutoff = now - 60_000L;
        Deque<Long> window = requestTimestamps.computeIfAbsent(sessionId, k -> new ArrayDeque<>());
        synchronized (window) {
            while (!window.isEmpty() && window.peekFirst() < cutoff) {
                window.pollFirst();
            }
            if (window.size() >= maxRequestsPerMinute) {
                throw new AiRateLimitException(
                        "Too many AI requests in a short time. Please wait a moment before sending more.");
            }
            window.addLast(now);
        }
    }

    private boolean isTimeoutCause(Throwable ex) {
        Throwable cursor = ex;
        while (cursor != null) {
            String name = cursor.getClass().getSimpleName().toLowerCase();
            if (name.contains("timeout")) {
                return true;
            }
            cursor = cursor.getCause();
        }
        return false;
    }
}
