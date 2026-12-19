package com.siamcode.backend.dto.response;

import java.util.List;

public record BlockerThemeResponse(String title, String summary, List<Long> blockerIds) {
}
