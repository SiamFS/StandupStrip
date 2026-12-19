package com.siamcode.backend.dto.response;

import java.time.LocalDateTime;
import java.util.List;

public record BlockerThemesResponse(
        List<BlockerThemeResponse> themes,
        int openCount,
        int groupedCount,
        int omittedCount,
        boolean stale,
        boolean aiAvailable,
        String aiModel,
        LocalDateTime generatedAt,
        LocalDateTime nextRefreshAt) {
}
