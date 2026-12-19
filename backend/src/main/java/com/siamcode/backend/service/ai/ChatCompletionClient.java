package com.siamcode.backend.service.ai;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import com.fasterxml.jackson.annotation.JsonProperty;
import com.siamcode.backend.config.AIConfig;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Calls an OpenAI-compatible {@code POST /chat/completions} endpoint and returns the
 * assistant's answer. HTTP errors and timeouts propagate as Spring
 * {@link org.springframework.web.client.RestClientException}s; a response without usable
 * content raises {@link AiCallException}.
 */
@Component
public class ChatCompletionClient {

    static final double TEMPERATURE = 0.5;
    static final int MAX_COMPLETION_TOKENS = 2048;

    private final AIConfig config;
    private final RestClient restClient;

    public ChatCompletionClient(AIConfig config, @Qualifier("aiRestClient") RestClient restClient) {
        this.config = config;
        this.restClient = restClient;
    }

    public String complete(String model, String systemPrompt, String userPrompt) {
        return complete(model, systemPrompt, userPrompt, null);
    }

    public String complete(String model, String systemPrompt, String userPrompt,
            Map<String, Object> responseFormat) {
        List<Map<String, String>> messages = new ArrayList<>(2);
        if (systemPrompt != null && !systemPrompt.isBlank()) {
            messages.add(Map.of("role", "system", "content", systemPrompt));
        }
        messages.add(Map.of("role", "user", "content", userPrompt));

        Map<String, Object> body = new LinkedHashMap<>();
        body.put("model", model);
        body.put("messages", messages);
        body.put("temperature", TEMPERATURE);
        body.put("max_completion_tokens", MAX_COMPLETION_TOKENS);
        if (!config.getReasoningEffort().isEmpty()) {
            body.put("reasoning_effort", config.getReasoningEffort());
        }
        if (responseFormat != null) {
            body.put("response_format", responseFormat);
        }

        ChatResponse response = restClient.post()
                .uri("/chat/completions")
                .contentType(MediaType.APPLICATION_JSON)
                .body(body)
                .retrieve()
                .body(ChatResponse.class);

        Choice choice = response == null || response.choices() == null || response.choices().isEmpty()
                ? null
                : response.choices().get(0);
        String content = choice == null || choice.message() == null ? null : choice.message().content();
        if (content == null || content.isBlank()) {
            String finishReason = choice == null ? "no choices" : choice.finishReason();
            throw new AiCallException("Model " + model + " returned no content (finish_reason: " + finishReason + ")");
        }
        return content;
    }

    @JsonIgnoreProperties(ignoreUnknown = true)
    record ChatResponse(List<Choice> choices) {
    }

    @JsonIgnoreProperties(ignoreUnknown = true)
    record Choice(Message message, @JsonProperty("finish_reason") String finishReason) {
    }

    @JsonIgnoreProperties(ignoreUnknown = true)
    record Message(String content) {
    }
}
