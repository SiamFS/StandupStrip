package com.siamcode.backend.util;

import org.junit.jupiter.api.Test;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

class BlockerTextTest {

    @Test
    void nonBlockerTextsAreNotBlockers() {
        List<String> notBlockers = List.of("", "   ", "None", "none.", "NONE!", "n/a", "N/A", "-", "--",
                "No blockers.", "no  blockers", "Nothing", "* none *");

        assertThat(notBlockers).allSatisfy(text -> assertThat(BlockerText.isBlocker(text)).as(text).isFalse());
    }

    @Test
    void nullIsNotABlocker() {
        assertThat(BlockerText.isBlocker(null)).isFalse();
    }

    @Test
    void realBlockersAreBlockers() {
        List<String> blockers = List.of("Waiting on API keys", "No access to staging", "none of the tests pass",
                "সার্ভার কাজ করছে না");

        assertThat(blockers).allSatisfy(text -> assertThat(BlockerText.isBlocker(text)).as(text).isTrue());
    }

    @Test
    void normalizeCollapsesWhitespaceStripsEdgesAndLowercases() {
        assertThat(BlockerText.normalize("  * No   Blockers.  ")).isEqualTo("no blockers");
        assertThat(BlockerText.normalize("None!")).isEqualTo("none");
    }
}
