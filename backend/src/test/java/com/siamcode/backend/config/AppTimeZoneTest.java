package com.siamcode.backend.config;

import org.junit.jupiter.api.Test;

import java.time.ZoneId;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class AppTimeZoneTest {

    @Test
    void blankOrNullGivesDhaka() {
        assertThat(AppTimeZone.resolve(null)).isEqualTo(AppTimeZone.DEFAULT);
        assertThat(AppTimeZone.resolve("")).isEqualTo(AppTimeZone.DEFAULT);
        assertThat(AppTimeZone.resolve("  ")).isEqualTo(AppTimeZone.DEFAULT);
    }

    @Test
    void acceptsValidIds() {
        assertThat(AppTimeZone.resolve("UTC")).isEqualTo(ZoneId.of("UTC"));
        assertThat(AppTimeZone.resolve(" Asia/Dhaka ")).isEqualTo(ZoneId.of("Asia/Dhaka"));
    }

    @Test
    void rejectsInvalidIdWithClearMessage() {
        assertThatThrownBy(() -> AppTimeZone.resolve("Mars/Base"))
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("APP_TIME_ZONE");
        assertThatThrownBy(() -> AppTimeZone.resolve("not a zone"))
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("APP_TIME_ZONE");
    }
}
