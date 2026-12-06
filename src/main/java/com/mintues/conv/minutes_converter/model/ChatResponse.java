package com.mintues.conv.minutes_converter.model;

import java.util.List;

/**
 * Response payload returned by Omni AI endpoints, indicating which Java tools executed.
 */
public record ChatResponse(
        String reply,
        List<String> usedTools,
        boolean providerAvailable,
        boolean aiGenerated) {
}
