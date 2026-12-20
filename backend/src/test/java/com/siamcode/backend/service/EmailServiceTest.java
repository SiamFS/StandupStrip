package com.siamcode.backend.service;

import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.test.util.ReflectionTestUtils;

import java.util.concurrent.CompletableFuture;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doNothing;
import static org.mockito.Mockito.spy;
import static org.mockito.Mockito.verify;

class EmailServiceTest {

    @Test
    void reservedDomainsAreRecognised() {
        assertThat(EmailService.isReservedAddress("a@demo.example.com")).isTrue();
        assertThat(EmailService.isReservedAddress("a@example.org")).isTrue();
        assertThat(EmailService.isReservedAddress("a@x.test")).isTrue();
        assertThat(EmailService.isReservedAddress("a@x.invalid")).isTrue();
        assertThat(EmailService.isReservedAddress("nobody")).isTrue();
        assertThat(EmailService.isReservedAddress("a@gmail.com")).isFalse();
        assertThat(EmailService.isReservedAddress("a@company.io")).isFalse();
    }

    @Test
    void trackedSendToReservedDomainIsSkippedWithoutHttp() {
        EmailService service = new EmailService();
        ReflectionTestUtils.setField(service, "brevoApiKey", "test-key");
        ReflectionTestUtils.setField(service, "brevoFromEmail", "noreply@company.io");

        CompletableFuture<Boolean> result = service.sendHtmlEmailTracked("a@demo.example.com", "Subject", "<p>Hi</p>");

        assertThat(result.isDone()).isTrue();
        assertThat(result.join()).isFalse();
    }

    @Test
    void trackedSendReportsNotSentWhenEmailIsNotConfigured() {
        EmailService service = new EmailService();
        ReflectionTestUtils.setField(service, "brevoApiKey", "");
        ReflectionTestUtils.setField(service, "brevoFromEmail", "");

        assertThat(service.isConfigured()).isFalse();
        assertThat(service.sendHtmlEmailTracked("owner@example.com", "Subject", "<p>Hi</p>").join()).isFalse();
    }

    @Test
    void blockerAlertEscapesUserTextAndLinksToTheBoard() {
        EmailService service = spy(new EmailService());
        ReflectionTestUtils.setField(service, "brevoApiKey", "test-key");
        ReflectionTestUtils.setField(service, "brevoFromEmail", "noreply@example.com");
        ReflectionTestUtils.setField(service, "frontendUrl", "https://app.example");
        doNothing().when(service).sendHtmlEmail(anyString(), anyString(), anyString());

        service.sendBlockerAlert("o@example.com", "<b>Sam</b>", "Core <Team>", "<script>x</script>\nline", 5L);

        ArgumentCaptor<String> subjectCaptor = ArgumentCaptor.forClass(String.class);
        ArgumentCaptor<String> htmlCaptor = ArgumentCaptor.forClass(String.class);
        verify(service).sendHtmlEmail(eq("o@example.com"), subjectCaptor.capture(), htmlCaptor.capture());
        assertThat(subjectCaptor.getValue()).isEqualTo("Blocker Alert: <b>Sam</b> in Core <Team>");
        String html = htmlCaptor.getValue();
        assertThat(html)
                .contains("&lt;b&gt;Sam&lt;/b&gt;")
                .contains("Core &lt;Team&gt;")
                .contains("&lt;script&gt;x&lt;/script&gt;<br/>line")
                .contains("https://app.example/teams/5/blockers")
                .doesNotContain("<script>");
    }
}
