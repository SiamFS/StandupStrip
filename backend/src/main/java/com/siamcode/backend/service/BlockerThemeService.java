package com.siamcode.backend.service;

import com.siamcode.backend.config.AIConfig;
import com.siamcode.backend.dto.response.BlockerThemeResponse;
import com.siamcode.backend.dto.response.BlockerThemesResponse;
import com.siamcode.backend.entity.Blocker;
import com.siamcode.backend.entity.BlockerStatus;
import com.siamcode.backend.entity.BlockerThemeReport;
import com.siamcode.backend.repository.BlockerRepository;
import com.siamcode.backend.repository.BlockerThemeReportRepository;
import com.siamcode.backend.service.ai.AiThemes;
import com.siamcode.backend.service.ai.BlockerPrompts;
import com.siamcode.backend.service.ai.RawTheme;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.stereotype.Service;
import tools.jackson.databind.json.JsonMapper;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.time.Clock;
import java.time.Duration;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashSet;
import java.util.HexFormat;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;

/**
 * Groups a team's open blockers into AI-written themes, cached in one report row per team.
 * <p>
 * The report is regenerated only when the open set changed and the 60 s cooldown has passed,
 * so repeat views and refreshes are free. The AI call runs outside any transaction; the
 * model's labels are mapped back to blocker ids and validated before anything is stored.
 */
@Service
@RequiredArgsConstructor
@Slf4j
public class BlockerThemeService {

    static final int MAX_BLOCKERS = 60;
    static final int MAX_THEMES = 8;
    static final int TITLE_MAX = 80;
    static final int SUMMARY_MAX = 300;
    static final Duration COOLDOWN = Duration.ofSeconds(60);

    private static final String OTHER_TITLE = "Other";
    private static final String OTHER_SUMMARY = "Blockers that didn't fit a theme.";

    private final BlockerRepository blockerRepository;
    private final BlockerThemeReportRepository reportRepository;
    private final BlockerService blockerService;
    private final AIService aiService;
    private final AIConfig aiConfig;
    private final JsonMapper jsonMapper;
    private final Clock clock;

    record StoredTheme(String title, String summary, List<Long> blockerIds) {
    }

    public BlockerThemesResponse getThemes(Long teamId, Long userId) {
        blockerService.requireMemberOfActiveTeam(teamId, userId);
        List<Blocker> open = openBlockers(teamId);
        Optional<BlockerThemeReport> maybeReport = reportRepository.findByTeamId(teamId);

        if (maybeReport.isEmpty()) {
            return new BlockerThemesResponse(List.of(), open.size(), 0, 0, !open.isEmpty(),
                    aiConfig.isConfigured(), null, null, null);
        }

        BlockerThemeReport report = maybeReport.get();
        Set<Long> openIds = new HashSet<>();
        for (Blocker blocker : open) {
            openIds.add(blocker.getId());
        }

        List<BlockerThemeResponse> themes = new ArrayList<>();
        Set<Long> groupedIds = new HashSet<>();
        for (StoredTheme stored : readThemes(report.getThemesJson())) {
            List<Long> ids = stored.blockerIds() == null ? List.of()
                    : stored.blockerIds().stream().filter(openIds::contains).toList();
            if (ids.isEmpty()) {
                continue;
            }
            groupedIds.addAll(ids);
            themes.add(new BlockerThemeResponse(stored.title(), stored.summary(), ids));
        }

        boolean stale = !fingerprint(open).equals(report.getFingerprint());
        int groupedCount = groupedIds.size();
        int omittedCount = stale ? 0 : Math.max(0, open.size() - groupedCount);
        LocalDateTime nextRefreshAt = nextRefreshAt(report.getGeneratedAt());

        return new BlockerThemesResponse(themes, open.size(), groupedCount, omittedCount, stale,
                report.getAiModel() != null, report.getAiModel(), report.getGeneratedAt(), nextRefreshAt);
    }

    public BlockerThemesResponse refreshThemes(Long teamId, Long userId) {
        blockerService.requireMemberOfActiveTeam(teamId, userId);
        List<Blocker> open = openBlockers(teamId);
        if (open.isEmpty()) {
            return getThemes(teamId, userId);
        }

        Optional<BlockerThemeReport> maybeReport = reportRepository.findByTeamId(teamId);
        String fingerprint = fingerprint(open);
        // PostgreSQL keeps microseconds, so the response matches what a later read returns
        LocalDateTime now = LocalDateTime.now(clock).truncatedTo(ChronoUnit.MICROS);

        if (maybeReport.isPresent()) {
            BlockerThemeReport report = maybeReport.get();
            if (report.getAiModel() != null && fingerprint.equals(report.getFingerprint())) {
                return getThemes(teamId, userId);
            }
            if (report.getGeneratedAt() != null && now.isBefore(report.getGeneratedAt().plus(COOLDOWN))) {
                return getThemes(teamId, userId);
            }
        }

        List<Blocker> recent = open.stream()
                .sorted(Comparator.comparing(Blocker::getReportedOn).thenComparing(Blocker::getId).reversed())
                .limit(MAX_BLOCKERS)
                .toList();
        LocalDate today = LocalDate.now(clock);
        List<BlockerPrompts.Entry> entries = recent.stream()
                .map(blocker -> new BlockerPrompts.Entry(blocker.getId(), blocker.getReportedByUserId(),
                        blocker.getText(), Math.max(0, ChronoUnit.DAYS.between(blocker.getReportedOn(), today))))
                .toList();
        BlockerPrompts.Prompt prompt = BlockerPrompts.themes(entries, aiConfig.getMaxInputChars());
        Optional<AiThemes> generated = aiService.groupBlockers(prompt);

        if (generated.isEmpty()) {
            saveReport(teamId, maybeReport.orElse(null), fingerprint, "[]", null, open.size(), now);
            return getThemes(teamId, userId);
        }

        String themesJson = jsonMapper.writeValueAsString(validate(generated.get(), prompt));
        saveReport(teamId, maybeReport.orElse(null), fingerprint, themesJson, generated.get().model(),
                entries.size(), now);
        return getThemes(teamId, userId);
    }

    private List<StoredTheme> validate(AiThemes generated, BlockerPrompts.Prompt prompt) {
        Map<String, Long> idByLabel = new LinkedHashMap<>();
        for (int i = 0; i < prompt.labels().size(); i++) {
            idByLabel.put(prompt.labels().get(i), prompt.blockerIds().get(i));
        }

        Set<String> usedLabels = new HashSet<>();
        Set<Long> usedIds = new HashSet<>();
        List<StoredTheme> themes = new ArrayList<>();
        for (RawTheme raw : generated.themes()) {
            if (themes.size() >= MAX_THEMES) {
                break;
            }
            if (raw == null) {
                continue;
            }
            String title = cut(raw.title(), TITLE_MAX);
            if (title.isEmpty()) {
                continue;
            }

            Set<String> themeLabels = new LinkedHashSet<>();
            if (raw.blockers() != null) {
                for (String label : raw.blockers()) {
                    if (label != null && idByLabel.containsKey(label) && !usedLabels.contains(label)) {
                        themeLabels.add(label);
                    }
                }
            }
            if (themeLabels.isEmpty()) {
                continue;
            }

            usedLabels.addAll(themeLabels);
            List<Long> ids = themeLabels.stream().map(idByLabel::get).toList();
            usedIds.addAll(ids);
            themes.add(new StoredTheme(title, cut(raw.summary(), SUMMARY_MAX), ids));
        }

        List<Long> leftovers = prompt.blockerIds().stream()
                .filter(id -> !usedIds.contains(id))
                .toList();
        if (!leftovers.isEmpty()) {
            themes.add(new StoredTheme(OTHER_TITLE, OTHER_SUMMARY, leftovers));
        }
        return themes;
    }

    private void saveReport(Long teamId, BlockerThemeReport existing, String fingerprint, String themesJson,
            String aiModel, int blockerCount, LocalDateTime generatedAt) {
        BlockerThemeReport report = existing != null ? existing : new BlockerThemeReport();
        report.setTeamId(teamId);
        report.setFingerprint(fingerprint);
        report.setThemesJson(themesJson);
        report.setAiModel(aiModel);
        report.setBlockerCount(blockerCount);
        report.setGeneratedAt(generatedAt);
        try {
            reportRepository.save(report);
        } catch (DataIntegrityViolationException e) {
            log.debug("Blocker theme report for team {} was inserted concurrently", teamId);
        }
    }

    private List<StoredTheme> readThemes(String themesJson) {
        if (themesJson == null || themesJson.isBlank()) {
            return List.of();
        }
        try {
            StoredTheme[] themes = jsonMapper.readValue(themesJson, StoredTheme[].class);
            return themes == null ? List.of() : List.of(themes);
        } catch (RuntimeException e) {
            log.warn("Stored blocker themes could not be read: {}", e.getClass().getSimpleName());
            return List.of();
        }
    }

    private LocalDateTime nextRefreshAt(LocalDateTime generatedAt) {
        if (generatedAt == null) {
            return null;
        }
        LocalDateTime next = generatedAt.plus(COOLDOWN);
        return next.isAfter(LocalDateTime.now(clock)) ? next : null;
    }

    private List<Blocker> openBlockers(Long teamId) {
        return blockerRepository.findByTeamIdAndStatusOrderByReportedOnAscIdAsc(teamId, BlockerStatus.OPEN);
    }

    private static String cut(String text, int maxChars) {
        String trimmed = text == null ? "" : text.strip();
        return trimmed.length() <= maxChars ? trimmed : trimmed.substring(0, maxChars);
    }

    /** SHA-256 hex of the open blockers sorted by id, joined as {@code id:version} with commas. */
    static String fingerprint(List<Blocker> open) {
        List<Blocker> sorted = new ArrayList<>(open);
        sorted.sort(Comparator.comparing(Blocker::getId));
        StringBuilder input = new StringBuilder();
        for (Blocker blocker : sorted) {
            if (input.length() > 0) {
                input.append(',');
            }
            input.append(blocker.getId()).append(':').append(blocker.getVersion());
        }
        try {
            MessageDigest digest = MessageDigest.getInstance("SHA-256");
            return HexFormat.of().formatHex(digest.digest(input.toString().getBytes(StandardCharsets.UTF_8)));
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException("SHA-256 is not available", e);
        }
    }
}
