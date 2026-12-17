package com.siamcode.backend.service;

import ch.qos.logback.classic.Logger;
import ch.qos.logback.classic.spi.ILoggingEvent;
import ch.qos.logback.core.read.ListAppender;
import com.siamcode.backend.config.AIConfig;
import com.siamcode.backend.entity.Standup;
import com.siamcode.backend.service.ai.AiCallException;
import com.siamcode.backend.service.ai.AiSummary;
import com.siamcode.backend.service.ai.ChatCompletionClient;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.slf4j.LoggerFactory;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.web.client.HttpClientErrorException;
import org.springframework.web.client.HttpServerErrorException;
import org.springframework.web.client.ResourceAccessException;

import java.nio.charset.StandardCharsets;
import java.time.LocalDate;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.contains;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class AIServiceTest {

    private static final String PRIMARY = "openai/gpt-oss-120b";
    private static final String FALLBACK = "openai/gpt-oss-20b";
    private static final String KEY = "gsk_secret_value_1234";
    private static final LocalDate DAY = LocalDate.of(2026, 12, 18);

    private final ChatCompletionClient client = mock(ChatCompletionClient.class);
    private ListAppender<ILoggingEvent> logs;

    private static List<Standup> standups() {
        Standup s = new Standup();
        s.setUserId(1L);
        s.setTeamId(1L);
        s.setDate(DAY);
        s.setYesterdayText("Built login");
        s.setTodayText("Write tests");
        s.setBlockersText("Waiting on API key");
        return List.of(s);
    }

    private AIService service(String key) {
        return new AIService(new AIConfig("https://example.invalid/v1", key, PRIMARY, FALLBACK, "low", 10, 16000),
                client);
    }

    @BeforeEach
    void captureLogs() {
        logs = new ListAppender<>();
        logs.start();
        ((Logger) LoggerFactory.getLogger(AIService.class)).addAppender(logs);
    }

    @AfterEach
    void releaseLogs() {
        ((Logger) LoggerFactory.getLogger(AIService.class)).detachAppender(logs);
    }

    @Test
    void usesPrimaryWhenItSucceeds() {
        when(client.complete(eq(PRIMARY), anyString(), anyString())).thenReturn("  AI summary  ");

        AiSummary summary = service(KEY).summarizeDaily(standups());

        assertThat(summary.text()).isEqualTo("AI summary");
        assertThat(summary.model()).isEqualTo(PRIMARY);
        assertThat(summary.isAi()).isTrue();
        verify(client, never()).complete(eq(FALLBACK), anyString(), anyString());
    }

    @Test
    void fallsBackOnRateLimit() {
        when(client.complete(eq(PRIMARY), anyString(), anyString()))
                .thenThrow(HttpClientErrorException.create(HttpStatus.TOO_MANY_REQUESTS, "Too Many Requests",
                        HttpHeaders.EMPTY, new byte[0], StandardCharsets.UTF_8));
        when(client.complete(eq(FALLBACK), anyString(), anyString())).thenReturn("fallback summary");

        AiSummary summary = service(KEY).summarizeDaily(standups());

        assertThat(summary.model()).isEqualTo(FALLBACK);
        assertThat(summary.text()).isEqualTo("fallback summary");
    }

    @Test
    void fallsBackWhenPrimaryReturnsBlank() {
        when(client.complete(eq(PRIMARY), anyString(), anyString()))
                .thenThrow(new AiCallException("Model " + PRIMARY + " returned no content (finish_reason: length)"));
        when(client.complete(eq(FALLBACK), anyString(), anyString())).thenReturn("fallback summary");

        assertThat(service(KEY).summarizeDaily(standups()).model()).isEqualTo(FALLBACK);
    }

    @Test
    void fallsBackOnTimeout() {
        when(client.complete(eq(PRIMARY), anyString(), anyString()))
                .thenThrow(new ResourceAccessException("I/O error: request timed out"));
        when(client.complete(eq(FALLBACK), anyString(), anyString())).thenReturn("fallback summary");

        assertThat(service(KEY).summarizeDaily(standups()).model()).isEqualTo(FALLBACK);
    }

    @Test
    void skipsFallbackOnUnauthorized() {
        when(client.complete(eq(PRIMARY), anyString(), anyString()))
                .thenThrow(HttpClientErrorException.create(HttpStatus.UNAUTHORIZED, "Unauthorized",
                        HttpHeaders.EMPTY, new byte[0], StandardCharsets.UTF_8));

        AiSummary summary = service(KEY).summarizeDaily(standups());

        assertThat(summary.model()).isEqualTo(AiSummary.TEMPLATE_MODEL);
        verify(client, never()).complete(eq(FALLBACK), anyString(), anyString());
    }

    @Test
    void returnsTemplateWhenAllFail() {
        when(client.complete(anyString(), anyString(), anyString()))
                .thenThrow(HttpServerErrorException.create(HttpStatus.SERVICE_UNAVAILABLE, "Unavailable",
                        HttpHeaders.EMPTY, new byte[0], StandardCharsets.UTF_8));

        AiSummary summary = service(KEY).summarizeDaily(standups());

        assertThat(summary.isAi()).isFalse();
        assertThat(summary.model()).isEqualTo(AiSummary.TEMPLATE_MODEL);
        assertThat(summary.text())
                .contains("Built login")
                .contains("Waiting on API key")
                .endsWith("⚠️ *AI summary was unavailable, so this is a template summary.*")
                .doesNotContain("GEMINI");
    }

    @Test
    void returnsTemplateWithoutCallWhenKeyMissing() {
        AiSummary summary = service("").summarizeDaily(standups());

        assertThat(summary.model()).isEqualTo(AiSummary.TEMPLATE_MODEL);
        verify(client, never()).complete(anyString(), anyString(), anyString());
    }

    @Test
    void weeklyUsesWeeklyPrompt() {
        when(client.complete(eq(PRIMARY), contains("week"), contains("2026-12-12 to 2026-12-18")))
                .thenReturn("weekly summary");

        AiSummary summary = service(KEY).summarizeWeekly(standups(), DAY.minusDays(6), DAY);

        assertThat(summary.text()).isEqualTo("weekly summary");
        assertThat(summary.model()).isEqualTo(PRIMARY);
    }

    @Test
    void logsNeverContainKey() {
        String leaky = "Invalid API Key: " + KEY;
        when(client.complete(eq(PRIMARY), anyString(), anyString()))
                .thenThrow(HttpClientErrorException.create(leaky, HttpStatus.TOO_MANY_REQUESTS, "Too Many Requests",
                        HttpHeaders.EMPTY, leaky.getBytes(StandardCharsets.UTF_8), StandardCharsets.UTF_8));
        when(client.complete(eq(FALLBACK), anyString(), anyString()))
                .thenThrow(new ResourceAccessException(leaky));

        service(KEY).summarizeDaily(standups());

        assertThat(logs.list).isNotEmpty();
        assertThat(logs.list).allSatisfy(event -> {
            assertThat(event.getFormattedMessage()).doesNotContain(KEY);
            assertThat(event.getThrowableProxy()).isNull();
        });
    }
}
