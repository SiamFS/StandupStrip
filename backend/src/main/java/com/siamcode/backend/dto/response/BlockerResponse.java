package com.siamcode.backend.dto.response;

import java.time.LocalDate;
import java.time.LocalDateTime;

public record BlockerResponse(
        Long id,
        Long teamId,
        Long standupId,
        Long reportedByUserId,
        String reportedByName,
        String text,
        LocalDate reportedOn,
        long ageDays,
        String status,
        LocalDateTime resolvedAt,
        Long resolvedByUserId,
        String resolvedByName,
        String resolutionNote) {
}
