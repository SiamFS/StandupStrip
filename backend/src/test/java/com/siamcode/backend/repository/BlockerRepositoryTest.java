package com.siamcode.backend.repository;

import com.siamcode.backend.entity.Blocker;
import com.siamcode.backend.entity.BlockerStatus;
import com.siamcode.backend.entity.Standup;
import com.siamcode.backend.support.TestcontainersConfiguration;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.jdbc.core.JdbcTemplate;

import java.time.LocalDate;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

@SpringBootTest
@Import(TestcontainersConfiguration.class)
class BlockerRepositoryTest {

    @Autowired
    private BlockerRepository blockerRepository;

    @Autowired
    private StandupRepository standupRepository;

    @Autowired
    private JdbcTemplate jdbcTemplate;

    @Test
    void deletingTheStandupKeepsTheBlockerUnlinked() {
        long teamId = 4001L;
        Standup standup = new Standup();
        standup.setTeamId(teamId);
        standup.setUserId(1L);
        standup.setDate(LocalDate.now());
        standup.setBlockersText("Waiting on API keys");
        standup = standupRepository.save(standup);

        Blocker blocker = blockerRepository
                .save(blocker(teamId, standup.getId(), LocalDate.now(), "Waiting on API keys"));

        jdbcTemplate.update("delete from standups where id = ?", standup.getId());

        Blocker reloaded = blockerRepository.findById(blocker.getId()).orElseThrow();
        assertThat(reloaded.getStandupId()).isNull();
        assertThat(reloaded.getText()).isEqualTo("Waiting on API keys");
    }

    @Test
    void listByTeamAndStatusReturnsOldestFirst() {
        long teamId = 4002L;
        LocalDate today = LocalDate.now();
        Blocker newer = blockerRepository.save(blocker(teamId, null, today.minusDays(1), "Newer"));
        Blocker oldest = blockerRepository.save(blocker(teamId, null, today.minusDays(5), "Oldest"));
        Blocker middle = blockerRepository.save(blocker(teamId, null, today.minusDays(3), "Middle"));
        blockerRepository.save(blocker(4003L, null, today.minusDays(10), "Other team"));
        Blocker resolved = blocker(teamId, null, today.minusDays(8), "Resolved");
        resolved.setStatus(BlockerStatus.RESOLVED);
        blockerRepository.save(resolved);

        List<Blocker> result = blockerRepository.findByTeamIdAndStatusOrderByReportedOnAscIdAsc(teamId,
                BlockerStatus.OPEN);

        assertThat(result).extracting(Blocker::getId)
                .containsExactly(oldest.getId(), middle.getId(), newer.getId());
    }

    private Blocker blocker(long teamId, Long standupId, LocalDate reportedOn, String text) {
        Blocker blocker = new Blocker();
        blocker.setTeamId(teamId);
        blocker.setStandupId(standupId);
        blocker.setReportedByUserId(1L);
        blocker.setReportedOn(reportedOn);
        blocker.setText(text);
        blocker.setStatus(BlockerStatus.OPEN);
        return blocker;
    }
}
