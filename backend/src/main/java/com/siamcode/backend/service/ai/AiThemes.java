package com.siamcode.backend.service.ai;

import java.util.List;

/** Themes generated from a team's open blockers, and the model that wrote them. */
public record AiThemes(List<RawTheme> themes, String model) {
}
