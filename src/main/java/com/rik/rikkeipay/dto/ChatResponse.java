package com.rik.rikkeipay.dto;

import java.time.Instant;

public record ChatResponse(
        String conversationId,
        String message,
        boolean toolExecuted,
        String status,
        Instant timestamp
) {

    public static ChatResponse success(String conversationId, String message, boolean toolExecuted) {
        return new ChatResponse(conversationId, message, toolExecuted, "SUCCESS", Instant.now());
    }

    public static ChatResponse failed(String conversationId, String errorMessage) {
        return new ChatResponse(conversationId, errorMessage, false, "FAILED", Instant.now());
    }
}