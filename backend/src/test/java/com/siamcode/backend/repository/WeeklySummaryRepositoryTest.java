package com.siamcode.backend.repository;

import com.siamcode.backend.entity.WeeklySummary;
import com.siamcode.backend.support.TestcontainersConfiguration;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;

import java.time.LocalDate;

import static org.assertj.core.api.Assertions.assertThat;

@SpringBootTest
@Import(TestcontainersConfiguration.class)
class WeeklySummaryRepositoryTest {

    @Autowired
    private WeeklySummaryRepository repository;

    @Test
    void markSentToOwnerSetsTheFlagOnThatSummaryOnly() {
        WeeklySummary target = repository.save(summary(3001L));
        WeeklySummary other = repository.save(summary(3002L));

        int updated = repository.markSentToOwner(target.getId());

        assertThat(updated).isEqualTo(1);
        assertThat(repository.findById(target.getId()).orElseThrow().isSentToOwner()).isTrue();
        assertThat(repository.findById(other.getId()).orElseThrow().isSentToOwner()).isFalse();
    }

    private static WeeklySummary summary(long teamId) {
        WeeklySummary summary = new WeeklySummary();
        summary.setTeamId(teamId);
        summary.setWeekStartDate(LocalDate.of(2026, 1, 12));
        summary.setWeekEndDate(LocalDate.of(2026, 1, 18));
        summary.setSummaryText("text");
        return summary;
    }
}
