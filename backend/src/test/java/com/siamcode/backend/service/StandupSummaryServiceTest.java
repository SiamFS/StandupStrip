package com.siamcode.backend.service;

import com.siamcode.backend.dto.response.StandupSummaryResponse;
import com.siamcode.backend.entity.Standup;
import com.siamcode.backend.entity.StandupSummary;
import com.siamcode.backend.exception.UnauthorizedException;
import com.siamcode.backend.repository.StandupSummaryRepository;
import com.siamcode.backend.service.ai.AiSummary;
import com.siamcode.backend.util.EntityMapper;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.mockito.InOrder;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.TransactionStatus;

import java.time.LocalDate;
import java.util.List;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyList;
import static org.mockito.Mockito.inOrder;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

class StandupSummaryServiceTest {

    private static final long TEAM = 5L;
    private static final long USER = 9L;
    private static final LocalDate DAY = LocalDate.of(2026, 12, 18);

    private final StandupSummaryRepository repository = mock(StandupSummaryRepository.class);
    private final StandupService standupService = mock(StandupService.class);
    private final AIService aiService = mock(AIService.class);
    private final TeamService teamService = mock(TeamService.class);
    private final PlatformTransactionManager transactionManager = mock(PlatformTransactionManager.class);
    private StandupSummaryService service;

    @BeforeEach
    void setUp() {
        service = new StandupSummaryService(repository, standupService, aiService, teamService, new EntityMapper(),
                transactionManager);
        when(transactionManager.getTransaction(any())).thenReturn(mock(TransactionStatus.class));
        when(teamService.isTeamMember(USER, TEAM)).thenReturn(true);
        Standup standup = new Standup();
        standup.setUserId(USER);
        standup.setDate(DAY);
        when(standupService.getStandupsForSummary(TEAM, DAY)).thenReturn(List.of(standup));
        when(repository.findByTeamIdAndDate(TEAM, DAY)).thenReturn(Optional.empty());
        when(repository.save(any(StandupSummary.class))).thenAnswer(invocation -> invocation.getArgument(0));
    }

    @Test
    void savesModelAndAiFlag() {
        when(aiService.summarizeDaily(anyList())).thenReturn(new AiSummary("AI text", "openai/gpt-oss-120b"));

        StandupSummaryResponse response = service.generateSummary(TEAM, DAY, USER);

        ArgumentCaptor<StandupSummary> saved = ArgumentCaptor.forClass(StandupSummary.class);
        verify(repository).save(saved.capture());
        assertThat(saved.getValue().getAiModel()).isEqualTo("openai/gpt-oss-120b");
        assertThat(saved.getValue().isGeneratedByAi()).isTrue();
        assertThat(response.getAiModel()).isEqualTo("openai/gpt-oss-120b");
        assertThat(response.getSummaryText()).isEqualTo("AI text");
    }

    @Test
    void templateIsSavedAsNotAi() {
        when(aiService.summarizeDaily(anyList())).thenReturn(AiSummary.template("template text"));

        StandupSummaryResponse response = service.generateSummary(TEAM, DAY, USER);

        assertThat(response.isGeneratedByAi()).isFalse();
        assertThat(response.getAiModel()).isEqualTo(AiSummary.TEMPLATE_MODEL);
    }

    @Test
    void replacesExistingSummaryInsideTheTransaction() {
        StandupSummary old = new StandupSummary();
        when(repository.findByTeamIdAndDate(TEAM, DAY)).thenReturn(Optional.of(old));
        when(aiService.summarizeDaily(anyList())).thenReturn(new AiSummary("AI text", "m"));

        service.generateSummary(TEAM, DAY, USER);

        InOrder order = inOrder(transactionManager, repository);
        order.verify(transactionManager).getTransaction(any());
        order.verify(repository).delete(old);
        order.verify(repository).save(any(StandupSummary.class));
        order.verify(transactionManager).commit(any());
    }

    @Test
    void aiCallHappensOutsideTransaction() {
        when(aiService.summarizeDaily(anyList())).thenReturn(new AiSummary("AI text", "m"));

        service.generateSummary(TEAM, DAY, USER);

        InOrder order = inOrder(aiService, transactionManager);
        order.verify(aiService).summarizeDaily(anyList());
        order.verify(transactionManager).getTransaction(any());
    }

    @Test
    void nonMemberIsRejectedBeforeAnyAiCall() {
        when(teamService.isTeamMember(USER, TEAM)).thenReturn(false);

        assertThatThrownBy(() -> service.generateSummary(TEAM, DAY, USER))
                .isInstanceOf(UnauthorizedException.class);

        verifyNoInteractions(aiService, transactionManager);
        verify(repository, never()).delete(any());
    }
}
