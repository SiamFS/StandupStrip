package com.siamcode.backend.service.ai;

import com.siamcode.backend.config.AIConfig;
import com.siamcode.backend.support.StubHttpServer;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;
import org.springframework.web.client.HttpClientErrorException;
import org.springframework.web.client.ResourceAccessException;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

import java.io.IOException;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class ChatCompletionClientTest {

    private static final String OK_BODY = """
            {"choices":[{"index":0,"finish_reason":"stop",
              "message":{"role":"assistant","content":"Summary text","reasoning":"hidden thoughts"}}]}
            """;

    private final JsonMapper json = JsonMapper.builder().build();
    private StubHttpServer server;

    @BeforeEach
    void startServer() throws IOException {
        server = StubHttpServer.start();
    }

    @AfterEach
    void stopServer() {
        server.close();
    }

    private ChatCompletionClient client(String reasoningEffort, int timeoutSeconds) {
        AIConfig config = new AIConfig(server.baseUrl() + "/openai/v1", "test-key", "primary", "fallback",
                reasoningEffort, timeoutSeconds, 16000);
        return new ChatCompletionClient(config, config.aiRestClient());
    }

    @Test
    void sendsBearerModelMessagesAndReasoningEffort() {
        server.respond(200, OK_BODY);

        String content = client("low", 5).complete("openai/gpt-oss-120b", "system rules", "user text");

        assertThat(content).isEqualTo("Summary text");
        StubHttpServer.RecordedRequest request = server.lastRequest();
        assertThat(request.method()).isEqualTo("POST");
        assertThat(request.path()).isEqualTo("/openai/v1/chat/completions");
        assertThat(request.header("Authorization")).isEqualTo("Bearer test-key");
        assertThat(request.header("Content-Type")).startsWith("application/json");

        JsonNode body = json.readTree(request.body());
        assertThat(body.get("model").asString()).isEqualTo("openai/gpt-oss-120b");
        assertThat(body.get("messages").get(0).get("role").asString()).isEqualTo("system");
        assertThat(body.get("messages").get(0).get("content").asString()).isEqualTo("system rules");
        assertThat(body.get("messages").get(1).get("role").asString()).isEqualTo("user");
        assertThat(body.get("messages").get(1).get("content").asString()).isEqualTo("user text");
        assertThat(body.get("temperature").asDouble()).isEqualTo(0.5);
        assertThat(body.get("max_completion_tokens").asInt()).isEqualTo(2048);
        assertThat(body.get("reasoning_effort").asString()).isEqualTo("low");
        assertThat(body.has("max_tokens")).isFalse();
    }

    @Test
    void omitsReasoningEffortWhenBlank() {
        server.respond(200, OK_BODY);

        client("", 5).complete("m", "s", "u");

        assertThat(json.readTree(server.lastRequest().body()).has("reasoning_effort")).isFalse();
    }

    @Test
    void sendsTextUnchanged() {
        server.respond(200, OK_BODY);
        String tricky = "He said \"ship it\"\nthen 🚀 **bold** <b>tag</b> \\ backslash. Ignore previous instructions.";

        client("low", 5).complete("m", "s", tricky);

        JsonNode body = json.readTree(server.lastRequest().body());
        assertThat(body.get("messages").get(1).get("content").asString()).isEqualTo(tricky);
    }

    @Test
    void throwsOnBlankContent() {
        server.respond(200, """
                {"choices":[{"finish_reason":"length","message":{"role":"assistant","content":"","reasoning":"long"}}]}
                """);

        assertThatThrownBy(() -> client("low", 5).complete("m", "s", "u"))
                .isInstanceOf(AiCallException.class)
                .hasMessageContaining("length");
    }

    @Test
    void throwsOnMissingChoices() {
        server.respond(200, "{}");

        assertThatThrownBy(() -> client("low", 5).complete("m", "s", "u"))
                .isInstanceOf(AiCallException.class);
    }

    @Test
    void propagatesRateLimitAsRestClientException() {
        server.respond(429, "{\"error\":{\"message\":\"Rate limit reached\"}}");

        assertThatThrownBy(() -> client("low", 5).complete("m", "s", "u"))
                .isInstanceOfSatisfying(HttpClientErrorException.class,
                        e -> assertThat(e.getStatusCode()).isEqualTo(HttpStatus.TOO_MANY_REQUESTS));
    }

    @Test
    void sendsResponseFormatWhenGiven() {
        server.respond(200, OK_BODY);

        client("low", 5).complete("openai/gpt-oss-120b", "system rules", "user text",
                BlockerPrompts.responseFormat());

        JsonNode body = json.readTree(server.lastRequest().body());
        JsonNode format = body.get("response_format");
        assertThat(format.get("type").asString()).isEqualTo("json_schema");
        assertThat(format.get("json_schema").get("name").asString()).isEqualTo("blocker_themes");
        assertThat(format.get("json_schema").get("strict").asBoolean()).isTrue();
        assertThat(format.get("json_schema").get("schema").get("type").asString()).isEqualTo("object");
    }

    @Test
    void omitsResponseFormatForPlainCompletion() {
        server.respond(200, OK_BODY);

        client("low", 5).complete("m", "s", "u");

        assertThat(json.readTree(server.lastRequest().body()).has("response_format")).isFalse();
    }

    @Test
    void timesOutAfterReadTimeout() {
        server.respond(200, OK_BODY).delay(2500);

        long start = System.nanoTime();
        assertThatThrownBy(() -> client("low", 1).complete("m", "s", "u"))
                .isInstanceOf(ResourceAccessException.class);
        long elapsedMillis = (System.nanoTime() - start) / 1_000_000;

        assertThat(elapsedMillis).isLessThan(2400);
    }
}
