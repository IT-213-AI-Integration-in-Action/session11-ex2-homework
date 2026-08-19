package com.rik.rikkeipay.config;

import org.springframework.ai.chat.memory.ChatMemory;
import org.springframework.ai.chat.memory.MessageWindowChatMemory;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/**
 * Chat Memory configuration.
 *
 * <p>Spring AI 2.0 no longer ships a dedicated {@code InMemoryChatMemory} class. The
 * replacement is {@link MessageWindowChatMemory} backed by the default
 * {@code InMemoryChatMemoryRepository}: an in-memory store that keeps the last N
 * messages per {@code conversationId}. This gives the Agent the ability to remember
 * earlier turns of the conversation, which is exactly what the "Slot Filling"
 * flow needs (e.g. the user gives the account number in turn 1 and the amount in
 * turn 2).
 *
 * <p>Storing by {@code conversationId} means each chat session is isolated and can be
 * resumed by simply re-sending the same {@code conversationId} in a later request.
 */
@Configuration
public class ChatMemoryConfig {

    @Bean
    public ChatMemory chatMemory() {
        return MessageWindowChatMemory.builder()
                .maxMessages(30)
                .build();
    }
}