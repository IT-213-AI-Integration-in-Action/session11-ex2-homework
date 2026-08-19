package com.rik.rikkeipay.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

public record ChatRequest(
        @NotBlank(message = "prompt must not be blank")
        @Size(max = 2000, message = "prompt must not exceed 2000 characters")
        String prompt,

        @Size(max = 128, message = "conversationId must not exceed 128 characters")
        String conversationId
) {
}