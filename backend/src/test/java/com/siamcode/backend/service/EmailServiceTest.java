package com.siamcode.backend.service;

import org.junit.jupiter.api.Test;
import org.springframework.test.util.ReflectionTestUtils;

import static org.assertj.core.api.Assertions.assertThat;

class EmailServiceTest {

    @Test
    void trackedSendReportsNotSentWhenEmailIsNotConfigured() {
        EmailService service = new EmailService();
        ReflectionTestUtils.setField(service, "brevoApiKey", "");
        ReflectionTestUtils.setField(service, "brevoFromEmail", "");

        assertThat(service.isConfigured()).isFalse();
        assertThat(service.sendHtmlEmailTracked("owner@example.com", "Subject", "<p>Hi</p>").join()).isFalse();
    }
}
