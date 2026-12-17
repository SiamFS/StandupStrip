package com.siamcode.backend.config;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.HttpHeaders;
import org.springframework.http.client.JdkClientHttpRequestFactory;
import org.springframework.web.client.RestClient;

import java.net.http.HttpClient;
import java.time.Duration;
import java.util.ArrayList;
import java.util.List;

/**
 * Settings for the OpenAI-compatible chat completions API used for standup summaries.
 * Defaults target Groq; any provider that speaks the same API works by changing the
 * {@code AI_CHAT_*} environment variables.
 */
@Configuration
public class AIConfig {

    static final Duration CONNECT_TIMEOUT = Duration.ofSeconds(3);

    private final String chatUrl;
    private final String chatKey;
    private final String chatModel;
    private final String chatFallbackModel;
    private final String reasoningEffort;
    private final int timeoutSeconds;
    private final int maxInputChars;

    public AIConfig(
            @Value("${ai.chat.url:https://api.groq.com/openai/v1}") String chatUrl,
            @Value("${ai.chat.key:}") String chatKey,
            @Value("${ai.chat.model:openai/gpt-oss-120b}") String chatModel,
            @Value("${ai.chat.fallback-model:openai/gpt-oss-20b}") String chatFallbackModel,
            @Value("${ai.chat.reasoning-effort:low}") String reasoningEffort,
            @Value("${ai.chat.timeout-seconds:10}") int timeoutSeconds,
            @Value("${ai.chat.max-input-chars:16000}") int maxInputChars) {
        this.chatUrl = trim(chatUrl);
        this.chatKey = trim(chatKey);
        this.chatModel = trim(chatModel);
        this.chatFallbackModel = trim(chatFallbackModel);
        this.reasoningEffort = trim(reasoningEffort);
        this.timeoutSeconds = timeoutSeconds;
        this.maxInputChars = maxInputChars;
    }

    private static String trim(String value) {
        return value == null ? "" : value.trim();
    }

    /** True when a key and at least one model are set, so an API call can be attempted. */
    public boolean isConfigured() {
        return !chatKey.isEmpty() && !chatModels().isEmpty();
    }

    /** Models to try in order: the primary, then the fallback. Blank and duplicate entries are dropped. */
    public List<String> chatModels() {
        List<String> models = new ArrayList<>(2);
        for (String model : List.of(chatModel, chatFallbackModel)) {
            if (!model.isEmpty() && !models.contains(model)) {
                models.add(model);
            }
        }
        return models;
    }

    public String getReasoningEffort() {
        return reasoningEffort;
    }

    public int getTimeoutSeconds() {
        return timeoutSeconds;
    }

    public int getMaxInputChars() {
        return maxInputChars;
    }

    /**
     * HTTP client for the chat API: base URL, bearer key, a 3 s connect timeout and a read
     * timeout of {@code ai.chat.timeout-seconds} per attempt. The key travels only in the
     * {@code Authorization} header, never in the URL.
     */
    @Bean
    public RestClient aiRestClient() {
        HttpClient httpClient = HttpClient.newBuilder()
                .connectTimeout(CONNECT_TIMEOUT)
                .build();
        JdkClientHttpRequestFactory requestFactory = new JdkClientHttpRequestFactory(httpClient);
        requestFactory.setReadTimeout(Duration.ofSeconds(timeoutSeconds));

        return RestClient.builder()
                .baseUrl(chatUrl)
                .defaultHeader(HttpHeaders.AUTHORIZATION, "Bearer " + chatKey)
                .requestFactory(requestFactory)
                .build();
    }
}
