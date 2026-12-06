package com.mintues.conv.minutes_converter.model;

/**
 * Request payload sent from the Omni AI chat UI to the backend controller.
 */
public record ChatRequest(String message) {
}
