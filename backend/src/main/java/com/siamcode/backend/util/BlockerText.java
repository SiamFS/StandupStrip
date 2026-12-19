package com.siamcode.backend.util;

import java.util.Locale;
import java.util.Set;

/** Decides whether a standup's blocker text reports a real blocker. Must match the rule in V3__blocker_board.sql. */
public final class BlockerText {

    static final Set<String> NOT_A_BLOCKER = Set.of("none", "no", "nope", "n/a", "na", "nil", "nothing",
            "no blockers", "no blocker", "none so far", "not blocked", "nothing blocking", "no blockers today",
            "no issues");
    private static final String EDGE_CHARS = " .,!;:-_*";

    private BlockerText() {
    }

    public static boolean isBlocker(String text) {
        if (text == null) {
            return false;
        }
        String normalized = normalize(text);
        return !normalized.isEmpty() && !NOT_A_BLOCKER.contains(normalized);
    }

    public static String normalize(String text) {
        if (text == null) {
            return "";
        }
        String collapsed = text.replaceAll("\\s+", " ");
        int start = 0;
        int end = collapsed.length();
        while (start < end && EDGE_CHARS.indexOf(collapsed.charAt(start)) >= 0) {
            start++;
        }
        while (end > start && EDGE_CHARS.indexOf(collapsed.charAt(end - 1)) >= 0) {
            end--;
        }
        return collapsed.substring(start, end).toLowerCase(Locale.ROOT);
    }
}
