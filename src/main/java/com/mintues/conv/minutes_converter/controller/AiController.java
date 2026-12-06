package com.mintues.conv.minutes_converter.controller;

import com.mintues.conv.minutes_converter.model.ChatRequest;
import com.mintues.conv.minutes_converter.model.ChatResponse;
import com.mintues.conv.minutes_converter.service.AiAssistantService;
import jakarta.servlet.http.HttpSession;
import java.util.Map;
import org.springframework.stereotype.Controller;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.ResponseBody;

/**
 * Serves the Omni AI chat page and handles chat API endpoints backed by Spring AI and session memory.
 */
@Controller
public class AiController {

    private final AiAssistantService aiAssistantService;

    public AiController(AiAssistantService aiAssistantService) {
        this.aiAssistantService = aiAssistantService;
    }

    @GetMapping("/ai")
    public String chatPage() {
        return "ai-chat";
    }

    @PostMapping("/api/ai/chat")
    @ResponseBody
    public ChatResponse chat(@RequestBody ChatRequest request, HttpSession session) {
        String message = request == null ? null : request.message();
        return aiAssistantService.chat(message, session.getId());
    }

    @PostMapping("/api/ai/clear")
    @ResponseBody
    public Map<String, String> clearChat(HttpSession session) {
        aiAssistantService.clearHistory(session.getId());
        return Map.of("status", "cleared");
    }

    @GetMapping("/api/ai/status")
    @ResponseBody
    public Map<String, Object> status() {
        return Map.of("providerAvailable", aiAssistantService.isProviderAvailable());
    }
}
