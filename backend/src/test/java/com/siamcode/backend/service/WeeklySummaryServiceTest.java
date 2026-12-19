package com.siamcode.backend.service;

import com.siamcode.backend.dto.response.WeeklySummaryResponse;
import com.siamcode.backend.entity.Standup;
import com.siamcode.backend.entity.Team;
import com.siamcode.backend.entity.User;
import com.siamcode.backend.entity.WeeklySummary;
import com.siamcode.backend.exception.BadRequestException;
import com.siamcode.backend.exception.ForbiddenException;
import com.siamcode.backend.repository.StandupRepository;
import com.siamcode.backend.repository.TeamRepository;
import com.siamcode.backend.repository.UserRepository;
import com.siamcode.backend.repository.WeeklySummaryRepository;
import com.siamcode.backend.service.ai.AiSummary;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.mockito.InOrder;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.TransactionStatus;

import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.List;
import java.util.Optional;
import java.util.concurrent.CompletableFuture;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyList;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.inOrder;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

class WeeklySummaryServiceTest {

    private static final long TEAM = 5L;
    private static final long OWNER = 9L;
    private static final long SUMMARY = 42L;
    private static final Clock CLOCK = Clock.fixed(Instant.parse("2026-12-19T18:30:00Z"),
            ZoneId.of("Asia/Dhaka"));

    private final WeeklySummaryRepository weeklyRepository = mock(WeeklySummaryRepository.class);
    private final StandupRepository standupRepository = mock(StandupRepository.class);
    private final TeamRepository teamRepository = mock(TeamRepository.class);
    private final UserRepository userRepository = mock(UserRepository.class);
    private final TeamService teamService = mock(TeamService.class);
    private final AIService aiService = mock(AIService.class);
    private final EmailService emailService = mock(EmailService.class);
    private final PlatformTransactionManager transactionManager = mock(PlatformTransactionManager.class);
    private WeeklySummaryService service;

    @BeforeEach
    void setUp() {
        service = new WeeklySummaryService(weeklyRepository, standupRepository, teamRepository, userRepository,
                teamService, aiService, emailService, transactionManager, CLOCK);
        when(transactionManager.getTransaction(any())).thenReturn(mock(TransactionStatus.class));

        Team team = new Team();
        team.setId(TEAM);
        team.setName("Core <Team>");
        team.setOwnerUserId(OWNER);
        when(teamRepository.findById(TEAM)).thenReturn(Optional.of(team));

        User owner = new User();
        owner.setId(OWNER);
        owner.setName("Owner & Co");
        owner.setEmail("owner@example.com");
        when(userRepository.findById(OWNER)).thenReturn(Optional.of(owner));

        Standup standup = new Standup();
        standup.setUserId(OWNER);
        standup.setDate(LocalDate.now(CLOCK));
        when(standupRepository.findByTeamIdAndDateBetween(eq(TEAM), any(), any())).thenReturn(List.of(standup));
        when(weeklyRepository.findByTeamIdAndWeekStartDate(eq(TEAM), any())).thenReturn(Optional.empty());
        when(weeklyRepository.save(any(WeeklySummary.class))).thenAnswer(invocation -> {
            WeeklySummary summary = invocation.getArgument(0);
            summary.setId(SUMMARY);
            return summary;
        });
        when(emailService.sendHtmlEmailTracked(anyString(), anyString(), anyString()))
                .thenReturn(CompletableFuture.completedFuture(true));
    }

    @Test
    void savesModelAndKeepsWeekHeader() {
        when(aiService.summarizeWeekly(anyList(), any(), any()))
                .thenReturn(new AiSummary("Weekly AI text", "openai/gpt-oss-20b"));

        WeeklySummaryResponse response = service.generateAndSendWeeklySummary(TEAM, OWNER);

        assertThat(response.aiModel()).isEqualTo("openai/gpt-oss-20b");
        assertThat(response.summaryText()).startsWith("## 📅 Weekly Summary: ").endsWith("Weekly AI text");
        assertThat(response.sentToOwner()).isTrue();
    }

    @Test
    void weekRangeEndsOnAppZoneToday() {
        when(aiService.summarizeWeekly(anyList(), any(), any())).thenReturn(new AiSummary("text", "m"));

        WeeklySummaryResponse response = service.generateAndSendWeeklySummary(TEAM, OWNER);

        assertThat(response.weekStartDate()).isEqualTo(LocalDate.of(2026, 12, 14));
        assertThat(response.weekEndDate()).isEqualTo(LocalDate.of(2026, 12, 20));
    }

    @Test
    void emailEscapesHtml() {
        when(aiService.summarizeWeekly(anyList(), any(), any()))
                .thenReturn(AiSummary.template("<script>alert(1)</script>\nline two"));

        service.generateAndSendWeeklySummary(TEAM, OWNER);

        ArgumentCaptor<String> html = ArgumentCaptor.forClass(String.class);
        verify(emailService).sendHtmlEmailTracked(eq("owner@example.com"), anyString(), html.capture());
        assertThat(html.getValue())
                .contains("&lt;script&gt;alert(1)&lt;/script&gt;<br/>line two")
                .doesNotContain("<script>")
                .contains("Core &lt;Team&gt;")
                .doesNotContain("Core <Team>")
                .contains("Owner &amp; Co");
    }

    @Test
    void emailSentOnlyAfterCommit() {
        when(aiService.summarizeWeekly(anyList(), any(), any())).thenReturn(new AiSummary("text", "m"));

        service.generateAndSendWeeklySummary(TEAM, OWNER);

        InOrder order = inOrder(aiService, transactionManager, weeklyRepository, emailService);
        order.verify(aiService).summarizeWeekly(anyList(), any(), any());
        order.verify(transactionManager).getTransaction(any());
        order.verify(weeklyRepository).save(any(WeeklySummary.class));
        order.verify(transactionManager).commit(any());
        order.verify(emailService).sendHtmlEmailTracked(anyString(), anyString(), anyString());
    }

    @Test
    void duplicateWeekInsideTransactionSendsNoEmail() {
        when(aiService.summarizeWeekly(anyList(), any(), any())).thenReturn(new AiSummary("text", "m"));
        when(weeklyRepository.findByTeamIdAndWeekStartDate(eq(TEAM), any()))
                .thenReturn(Optional.empty())
                .thenReturn(Optional.of(new WeeklySummary()));

        assertThatThrownBy(() -> service.generateAndSendWeeklySummary(TEAM, OWNER))
                .isInstanceOf(BadRequestException.class)
                .hasMessageContaining("already exists");

        verify(weeklyRepository, never()).save(any());
        verify(transactionManager).rollback(any());
        verifyNoInteractions(emailService);
    }

    @Test
    void emailFailureStillSavesSummary() {
        when(aiService.summarizeWeekly(anyList(), any(), any())).thenReturn(new AiSummary("text", "m"));
        doThrow(new IllegalStateException("send failed"))
                .when(emailService).sendHtmlEmailTracked(anyString(), anyString(), anyString());

        WeeklySummaryResponse response = service.generateAndSendWeeklySummary(TEAM, OWNER);

        assertThat(response.sentToOwner()).isFalse();
        assertThat(response.aiModel()).isEqualTo("m");
        verify(weeklyRepository, never()).markSentToOwner(any());
    }

    @Test
    void acceptedEmailMarksSummarySent() {
        when(aiService.summarizeWeekly(anyList(), any(), any())).thenReturn(new AiSummary("text", "m"));

        WeeklySummaryResponse response = service.generateAndSendWeeklySummary(TEAM, OWNER);

        assertThat(response.sentToOwner()).isTrue();
        verify(weeklyRepository).markSentToOwner(SUMMARY);
    }

    @Test
    void rejectedOrSkippedEmailLeavesSummaryUnsent() {
        when(aiService.summarizeWeekly(anyList(), any(), any())).thenReturn(new AiSummary("text", "m"));
        when(emailService.sendHtmlEmailTracked(anyString(), anyString(), anyString()))
                .thenReturn(CompletableFuture.completedFuture(false));

        WeeklySummaryResponse response = service.generateAndSendWeeklySummary(TEAM, OWNER);

        assertThat(response.sentToOwner()).isFalse();
        verify(weeklyRepository, never()).markSentToOwner(any());
    }

    @Test
    void slowEmailIsStillRecordedAfterTheRequestReturns() {
        when(aiService.summarizeWeekly(anyList(), any(), any())).thenReturn(new AiSummary("text", "m"));
        CompletableFuture<Boolean> pending = new CompletableFuture<>();
        when(emailService.sendHtmlEmailTracked(anyString(), anyString(), anyString())).thenReturn(pending);

        WeeklySummaryResponse response = service.generateAndSendWeeklySummary(TEAM, OWNER);

        assertThat(response.sentToOwner()).isFalse();
        verify(weeklyRepository, never()).markSentToOwner(any());

        pending.complete(true);

        verify(weeklyRepository).markSentToOwner(SUMMARY);
    }

    @Test
    void nonOwnerIsRejectedBeforeAnyAiCall() {
        assertThatThrownBy(() -> service.generateAndSendWeeklySummary(TEAM, 1234L))
                .isInstanceOf(ForbiddenException.class);

        verifyNoInteractions(aiService, transactionManager, emailService);
    }
}
