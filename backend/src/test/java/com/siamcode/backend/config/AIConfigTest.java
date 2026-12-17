package com.siamcode.backend.config;

import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

class AIConfigTest {

    private static AIConfig config(String key, String model, String fallback) {
        return new AIConfig("https://example.invalid/v1", key, model, fallback, "low", 10, 16000);
    }

    @Test
    void chatModelsDropsBlankAndDuplicateFallback() {
        assertThat(config("k", "openai/gpt-oss-120b", "openai/gpt-oss-20b").chatModels())
                .containsExactly("openai/gpt-oss-120b", "openai/gpt-oss-20b");
        assertThat(config("k", "openai/gpt-oss-120b", "").chatModels())
                .containsExactly("openai/gpt-oss-120b");
        assertThat(config("k", "openai/gpt-oss-120b", " openai/gpt-oss-120b ").chatModels())
                .containsExactly("openai/gpt-oss-120b");
        assertThat(config("k", " ", "openai/gpt-oss-20b").chatModels())
                .containsExactly("openai/gpt-oss-20b");
    }

    @Test
    void isConfiguredOnlyWithKeyAndModel() {
        assertThat(config("k", "m", "").isConfigured()).isTrue();
        assertThat(config("", "m", "").isConfigured()).isFalse();
        assertThat(config("   ", "m", "").isConfigured()).isFalse();
        assertThat(config("k", "", "").isConfigured()).isFalse();
    }
}
