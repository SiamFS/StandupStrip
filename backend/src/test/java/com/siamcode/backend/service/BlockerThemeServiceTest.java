package com.siamcode.backend.service;

import com.siamcode.backend.config.AIConfig;
import com.siamcode.backend.dto.response.BlockerThemeResponse;
import com.siamcode.backend.dto.response.BlockerThemesResponse;
import com.siamcode.backend.entity.Blocker;
import com.siamcode.backend.entity.BlockerStatus;
import com.siamcode.backend.entity.BlockerThemeReport;
import com.siamcode.backend.exception.ForbiddenException;
import com.siamcode.backend.repository.BlockerRepository;
import com.siamcode.backend.repository.BlockerThemeReportRepository;
import com.siamcode.backend.service.ai.AiThemes;
import com.siamcode.backend.service.ai.BlockerPrompts;
import com.siamcode.backend.service.ai.RawTheme;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import tools.jackson.databind.json.JsonMapper;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.time.Clock;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.HexFormat;
import java.util.List;
import java.util.Optional;
import java.util.concurrent.atomic.AtomicReference;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

class BlockerThemeServiceTest {

    private static final long TEAM = 5L;
    private static final long USER = 7L;
    private static final LocalDateTime NOW = LocalDateTime.of(2026, 12, 19, 10, 0);
    private static final Clock CLOCK = Clock.fixed(NOW.toInstant(ZoneOffset.UTC), ZoneOffset.UTC);

    private final BlockerRepository blockerRepository = mock(BlockerRepository.class);
    private final BlockerThemeReportRepository reportRepository = mock(BlockerThemeReportRepository.class);
    private final BlockerService blockerService = mock(BlockerService.class);
    private final AIService aiService = mock(AIService.class);
    private final JsonMapper jsonMapper = JsonMapper.builder().build();
    private final AIConfig aiConfig = new AIConfig("https://example.invalid/v1", "key", "primary", "fallback",
            "low", 10, 16000);
    private final AtomicReference<BlockerThemeReport> storedReport = new AtomicReference<>();
    private final BlockerThemeService service = new BlockerThemeService(blockerRepository, reportRepository,
            blockerService, aiService, aiConfig, jsonMapper, CLOCK);

    @BeforeEach
    void setUp() {
        when(blockerService.requireMemberOfActiveTeam(TEAM, USER)).thenReturn(null);
        when(reportRepository.findByTeamId(TEAM)).thenAnswer(invocation -> Optional.ofNullable(storedReport.get()));
        when(reportRepository.save(any(BlockerThemeReport.class))).thenAnswer(invocation -> {
            BlockerThemeReport report = invocation.getArgument(0);
            storedReport.set(report);
            return report;
        });
    }

    @Test
    void noOpenBlockersMakesNoAiCall() {
        stubOpen();

        BlockerThemesResponse response = service.refreshThemes(TEAM, USER);

        assertThat(response.themes()).isEmpty();
        assertThat(response.openCount()).isZero();
        assertThat(response.stale()).isFalse();
        verifyNoInteractions(aiService);
    }

    @Test
    void unchangedOpenSetUsesTheCachedReport() {
        Blocker open = blocker(10, 1, "CI is red", LocalDate.of(2026, 12, 17), 3);
        stubOpen(open);
        storedReport.set(report(fingerprint("10:3"),
                "[{\"title\":\"CI\",\"summary\":\"Fix the build.\",\"blockerIds\":[10]}]",
                "primary", 1, NOW.minusSeconds(5)));

        BlockerThemesResponse response = service.refreshThemes(TEAM, USER);

        assertThat(response.themes()).extracting(BlockerThemeResponse::title).containsExactly("CI");
        assertThat(response.aiAvailable()).isTrue();
        verifyNoInteractions(aiService);
    }

    @Test
    void changedOpenSetRegeneratesAndSavesTheReport() {
        Blocker open = blocker(10, 1, "CI is red", LocalDate.of(2026, 12, 17), 1);
        stubOpen(open);
        storedReport.set(report("old", "[]", null, 1, NOW.minusSeconds(120)));
        when(aiService.groupBlockers(any())).thenReturn(Optional.of(new AiThemes(
                List.of(new RawTheme("CI", "Fix the build.", List.of("B1"))), "primary")));

        BlockerThemesResponse response = service.refreshThemes(TEAM, USER);

        ArgumentCaptor<BlockerThemeReport> captor = ArgumentCaptor.forClass(BlockerThemeReport.class);
        verify(reportRepository).save(captor.capture());
        BlockerThemeReport saved = captor.getValue();
        assertThat(saved.getFingerprint()).isEqualTo(fingerprint("10:1"));
        assertThat(saved.getAiModel()).isEqualTo("primary");
        assertThat(saved.getBlockerCount()).isEqualTo(1);
        assertThat(saved.getThemesJson()).contains("CI").contains("10");
        assertThat(response.themes()).extracting(BlockerThemeResponse::title).containsExactly("CI");
    }

    @Test
    void cooldownReturnsTheCachedReport() {
        Blocker open = blocker(10, 1, "CI is red", LocalDate.of(2026, 12, 17), 1);
        stubOpen(open);
        storedReport.set(report("different",
                "[{\"title\":\"Old\",\"summary\":\"Old summary.\",\"blockerIds\":[10]}]",
                "primary", 1, NOW.minusSeconds(30)));

        BlockerThemesResponse response = service.refreshThemes(TEAM, USER);

        assertThat(response.nextRefreshAt()).isEqualTo(NOW.plusSeconds(30));
        assertThat(response.themes()).extracting(BlockerThemeResponse::title).containsExactly("Old");
        verifyNoInteractions(aiService);
    }

    @Test
    void aiEmptySavesReportWithNullModel() {
        Blocker open = blocker(10, 1, "CI is red", LocalDate.of(2026, 12, 17), 1);
        stubOpen(open);
        when(aiService.groupBlockers(any())).thenReturn(Optional.empty());

        BlockerThemesResponse response = service.refreshThemes(TEAM, USER);

        assertThat(storedReport.get().getAiModel()).isNull();
        assertThat(storedReport.get().getThemesJson()).isEqualTo("[]");
        assertThat(storedReport.get().getBlockerCount()).isEqualTo(1);
        assertThat(response.aiAvailable()).isFalse();
        assertThat(response.themes()).isEmpty();
    }

    @Test
    void validationDropsUnknownLabelsAndDuplicates() {
        Blocker first = blocker(10, 1, "CI is red", LocalDate.of(2026, 12, 18), 1);
        Blocker second = blocker(11, 2, "Waiting on review", LocalDate.of(2026, 12, 17), 1);
        Blocker third = blocker(12, 1, "Flaky tests", LocalDate.of(2026, 12, 16), 1);
        stubOpen(first, second, third);
        when(aiService.groupBlockers(any())).thenReturn(Optional.of(new AiThemes(List.of(
                new RawTheme("CI", "Fix the build.", List.of("B1", "B9", "B2")),
                new RawTheme("CI again", "Duplicate.", List.of("B1", "B3")),
                new RawTheme("  ", "Blank title.", List.of("B2"))), "primary")));

        service.refreshThemes(TEAM, USER);

        List<BlockerThemeService.StoredTheme> stored = readStoredThemes();
        assertThat(stored).hasSize(2);
        assertThat(stored.get(0).title()).isEqualTo("CI");
        assertThat(stored.get(0).blockerIds()).containsExactly(10L, 11L);
        assertThat(stored.get(1).title()).isEqualTo("CI again");
        assertThat(stored.get(1).blockerIds()).containsExactly(12L);
    }

    @Test
    void leftoverBlockersLandInOther() {
        Blocker first = blocker(10, 1, "CI is red", LocalDate.of(2026, 12, 18), 1);
        Blocker second = blocker(11, 2, "Waiting on review", LocalDate.of(2026, 12, 17), 1);
        Blocker third = blocker(12, 1, "Flaky tests", LocalDate.of(2026, 12, 16), 1);
        stubOpen(first, second, third);
        when(aiService.groupBlockers(any())).thenReturn(Optional.of(new AiThemes(
                List.of(new RawTheme("CI", "Fix the build.", List.of("B1"))), "primary")));

        service.refreshThemes(TEAM, USER);

        List<BlockerThemeService.StoredTheme> stored = readStoredThemes();
        assertThat(stored).hasSize(2);
        assertThat(stored.get(1).title()).isEqualTo("Other");
        assertThat(stored.get(1).summary()).isEqualTo("Blockers that didn't fit a theme.");
        assertThat(stored.get(1).blockerIds()).containsExactly(11L, 12L);
    }

    @Test
    void moreThanEightThemesAreCutToEightAndTheRestGoToOther() {
        List<Blocker> blockers = new ArrayList<>();
        for (int i = 0; i < 9; i++) {
            blockers.add(blocker(10 + i, 1, "Blocker " + i,
                    LocalDate.of(2026, 12, 18).minusDays(i), 1));
        }
        stubOpen(blockers.toArray(new Blocker[0]));
        List<RawTheme> rawThemes = new ArrayList<>();
        for (int i = 1; i <= 9; i++) {
            rawThemes.add(new RawTheme("Theme " + i, "Summary " + i, List.of("B" + i)));
        }
        when(aiService.groupBlockers(any()))
                .thenReturn(Optional.of(new AiThemes(rawThemes, "primary")));

        service.refreshThemes(TEAM, USER);

        List<BlockerThemeService.StoredTheme> stored = readStoredThemes();
        assertThat(stored).hasSize(9);
        assertThat(stored.get(7).title()).isEqualTo("Theme 8");
        assertThat(stored.get(8).title()).isEqualTo("Other");
        assertThat(stored.get(8).blockerIds()).containsExactly(18L);
    }

    @Test
    void longTitleAndSummaryAreCutToTheirLimits() {
        Blocker open = blocker(10, 1, "CI is red", LocalDate.of(2026, 12, 18), 1);
        stubOpen(open);
        when(aiService.groupBlockers(any())).thenReturn(Optional.of(new AiThemes(
                List.of(new RawTheme("t".repeat(100), "s".repeat(400), List.of("B1"))), "primary")));

        service.refreshThemes(TEAM, USER);

        BlockerThemeService.StoredTheme theme = readStoredThemes().get(0);
        assertThat(theme.title()).hasSize(80);
        assertThat(theme.summary()).hasSize(300);
    }

    @Test
    void getThemesHidesBlockersThatAreNoLongerOpenAndFlagsStale() {
        Blocker open = blocker(10, 1, "CI is red", LocalDate.of(2026, 12, 18), 1);
        stubOpen(open);
        storedReport.set(report(fingerprint("10:1,99:1"),
                "[{\"title\":\"CI\",\"summary\":\"x\",\"blockerIds\":[10,99]},"
                        + "{\"title\":\"Gone\",\"summary\":\"y\",\"blockerIds\":[99]}]",
                "primary", 2, NOW.minusSeconds(5)));

        BlockerThemesResponse response = service.getThemes(TEAM, USER);

        assertThat(response.themes()).extracting(BlockerThemeResponse::title).containsExactly("CI");
        assertThat(response.themes().get(0).blockerIds()).containsExactly(10L);
        assertThat(response.stale()).isTrue();
        assertThat(response.groupedCount()).isEqualTo(1);
        assertThat(response.omittedCount()).isZero();
    }

    @Test
    void moreThanSixtyOpenBlockersSendsOnlySixty() {
        List<Blocker> blockers = new ArrayList<>();
        for (int i = 0; i < 61; i++) {
            blockers.add(blocker(10 + i, 1, "Blocker " + i,
                    LocalDate.of(2026, 12, 18).minusDays(i), 1));
        }
        stubOpen(blockers.toArray(new Blocker[0]));
        when(aiService.groupBlockers(any())).thenReturn(Optional.of(new AiThemes(
                List.of(new RawTheme("CI", "Fix it.", List.of("B1"))), "primary")));

        BlockerThemesResponse response = service.refreshThemes(TEAM, USER);

        ArgumentCaptor<BlockerPrompts.Prompt> promptCaptor = ArgumentCaptor.forClass(BlockerPrompts.Prompt.class);
        verify(aiService).groupBlockers(promptCaptor.capture());
        assertThat(promptCaptor.getValue().blockerIds()).hasSize(60);
        assertThat(storedReport.get().getBlockerCount()).isEqualTo(60);
        assertThat(response.openCount()).isEqualTo(61);
        assertThat(response.omittedCount()).isEqualTo(1);
    }

    @Test
    void nonMemberIsForbidden() {
        when(blockerService.requireMemberOfActiveTeam(TEAM, USER))
                .thenThrow(new ForbiddenException("You are not a member of this team"));

        assertThatThrownBy(() -> service.getThemes(TEAM, USER))
                .isInstanceOf(ForbiddenException.class);
    }

    private void stubOpen(Blocker... blockers) {
        when(blockerRepository.findByTeamIdAndStatusOrderByReportedOnAscIdAsc(TEAM, BlockerStatus.OPEN))
                .thenReturn(List.of(blockers));
    }

    private List<BlockerThemeService.StoredTheme> readStoredThemes() {
        BlockerThemeService.StoredTheme[] themes = jsonMapper.readValue(storedReport.get().getThemesJson(),
                BlockerThemeService.StoredTheme[].class);
        return List.of(themes);
    }

    private static Blocker blocker(long id, long reporterId, String text, LocalDate reportedOn, long version) {
        Blocker blocker = new Blocker();
        blocker.setId(id);
        blocker.setTeamId(TEAM);
        blocker.setReportedByUserId(reporterId);
        blocker.setText(text);
        blocker.setReportedOn(reportedOn);
        blocker.setStatus(BlockerStatus.OPEN);
        blocker.setVersion(version);
        return blocker;
    }

    private static BlockerThemeReport report(String fingerprint, String themesJson, String aiModel,
            int blockerCount, LocalDateTime generatedAt) {
        BlockerThemeReport report = new BlockerThemeReport();
        report.setTeamId(TEAM);
        report.setFingerprint(fingerprint);
        report.setThemesJson(themesJson);
        report.setAiModel(aiModel);
        report.setBlockerCount(blockerCount);
        report.setGeneratedAt(generatedAt);
        return report;
    }

    private static String fingerprint(String joined) {
        try {
            MessageDigest digest = MessageDigest.getInstance("SHA-256");
            return HexFormat.of().formatHex(digest.digest(joined.getBytes(StandardCharsets.UTF_8)));
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException("SHA-256 is not available", e);
        }
    }
}
