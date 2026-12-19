package com.siamcode.backend.config;

import org.junit.jupiter.api.Test;

import java.time.ZoneId;

import static org.assertj.core.api.Assertions.assertThat;

class ClockConfigTest {

    @Test
    void clockUsesConfiguredZone() {
        assertThat(new ClockConfig().clock("UTC").getZone()).isEqualTo(ZoneId.of("UTC"));
    }

    @Test
    void clockDefaultsToDhakaWhenBlank() {
        assertThat(new ClockConfig().clock("  ").getZone()).isEqualTo(ZoneId.of("Asia/Dhaka"));
    }
}
