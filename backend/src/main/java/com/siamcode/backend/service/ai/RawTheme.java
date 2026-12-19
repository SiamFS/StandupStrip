package com.siamcode.backend.service.ai;

import java.util.List;

/** One theme as the model returned it, before labels are mapped to blocker ids and validated. */
public record RawTheme(String title, String summary, List<String> blockers) {
}
