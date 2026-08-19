package com.rik.rikkeipay.configuration;


import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.ai.chat.client.ChatClient;
import org.springframework.ai.chat.model.ChatModel;
import org.springframework.ai.ollama.OllamaChatModel;
import org.springframework.ai.ollama.api.OllamaApi;
import org.springframework.ai.ollama.api.OllamaChatOptions;
import org.springframework.ai.ollama.api.OllamaModel;
import org.springframework.ai.openai.OpenAiChatModel;
import org.springframework.ai.openai.OpenAiChatOptions;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Primary;
import org.springframework.context.annotation.Profile;

/**
 * Configuration class supporting Hybrid Runtime LLM Switching.
 * Uses Spring Profiles to alternate between local runtime (Ollama) and cloud runtime (9Router/OpenAI API).
 */
@Configuration
public class ChatModelConfiguration {

    private static final Logger log = LoggerFactory.getLogger(ChatModelConfiguration.class);

    // ==========================================
    // LOCAL PROFILE: Ollama Runtime Configuration
    // ==========================================
    @Configuration
    @Profile("local")
    public static class LocalChatModelConfiguration {

        @Value("${spring.ai.ollama.base-url:}")
        private String baseUrl;

        @Value("${spring.ai.ollama.chat.options.model:}")
        private String modelName;

        @Value("${spring.ai.ollama.chat.options.temperature:}")
        private Double defaultTemperature;

        @Bean(name = {"chatModel", "customOllamaChatModel"})
        @Primary
        public ChatModel customOllamaChatModel() {
            log.info("Initializing Local Hybrid Profile using Ollama ChatModel at [{}] with model [{}]", baseUrl, modelName);

            OllamaApi ollamaApi = OllamaApi.builder()
                    .baseUrl(baseUrl)
                    .build();

            OllamaChatOptions defaultOptions = OllamaChatOptions.builder()
                    .model(resolveOllamaModel(modelName))
                    .temperature(defaultTemperature != null ? defaultTemperature : 0.2)
                    .build();

            return OllamaChatModel.builder()
                    .ollamaApi(ollamaApi)
                    .options(defaultOptions)
                    .build();
        }

        private OllamaModel resolveOllamaModel(String modelName) {
            if (modelName != null && !modelName.isBlank()) {
                for (OllamaModel model : OllamaModel.values()) {
                    if (model.id().equalsIgnoreCase(modelName) || model.name().equalsIgnoreCase(modelName)) {
                        return model;
                    }
                }
            }
            log.warn("Unknown Ollama model [{}], falling back to default", modelName);
            return OllamaModel.LLAMA3;
        }
    }

    // ==========================================
    // CLOUD PROFILE: Google Gemini / GenAI Configuration (OpenAI Compatible)
    // ==========================================
    @Configuration
    @Profile("cloud")
    public static class CloudChatModelConfiguration {

        @Value("${spring.ai.openai.base-url:}")
        private String baseUrl;

        @Value("${spring.ai.openai.api-key:}")
        private String apiKey;

        @Value("${spring.ai.openai.chat.options.model:}")
        private String modelName;

        @Value("${spring.ai.openai.chat.options.temperature:}")
        private Double defaultTemperature;

        @Bean(name = {"chatModel", "customOpenAiChatModel"})
        @Primary
        public ChatModel customOpenAiChatModel() {
            log.info("Initializing Cloud Profile using OpenRouter at [{}] with model [{}]", baseUrl, modelName);

            OpenAiChatOptions defaultOptions = OpenAiChatOptions.builder()
                    .baseUrl(baseUrl)
                    .apiKey(apiKey)
                    .model(modelName)
                    .temperature(defaultTemperature != null ? defaultTemperature : 0.5)
                    .build();

            return OpenAiChatModel.builder()
                    .options(defaultOptions)
                    .build();
        }
    }

    /**
     * Exposes a unified ChatClient.Builder bean constructed from whichever ChatModel bean is active.
     *
     * @param chatModel Active ChatModel bean (Ollama or OpenAI)
     * @return Configured ChatClient.Builder
     */
    @Bean
    public ChatClient.Builder chatClientBuilder(ChatModel chatModel) {
        log.info("Building unified ChatClient.Builder with active ChatModel implementation: {}", chatModel.getClass().getSimpleName());
        return ChatClient.builder(chatModel);
    }
}