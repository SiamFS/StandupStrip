package com.siamcode.backend;

import com.siamcode.backend.support.TestcontainersConfiguration;
import com.siamcode.backend.util.BlockerText;
import org.flywaydb.core.Flyway;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.jdbc.core.JdbcTemplate;

import javax.sql.DataSource;
import java.sql.Date;
import java.sql.Timestamp;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.Arrays;
import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;

@SpringBootTest
@Import(TestcontainersConfiguration.class)
class BlockerBackfillTest {

    private static final List<String> SAMPLES = Arrays.asList(
            null, "", "   ", "None", "none.", "NONE!", "n/a", "N/A", "-", "--",
            "No blockers.", "no  blockers", "Nothing", "* none *",
            "Waiting on API keys", "No access to staging", "none of the tests pass",
            "সার্ভার কাজ করছে না");

    @Autowired
    private DataSource dataSource;

    @Autowired
    private JdbcTemplate jdbcTemplate;

    @Test
    void backfillOpensRecentBlockersAndClosesOldOnes() {
        Flyway.configure().dataSource(dataSource).schemas("backfill_check").target("2").load().migrate();

        LocalDate today = jdbcTemplate.queryForObject("select current_date", LocalDate.class);
        Timestamp now = Timestamp.valueOf(LocalDateTime.now());
        insertStandup("backfill_check", null, 1L, 1L, today, "Waiting on API keys", now);
        insertStandup("backfill_check", null, 1L, 2L, today, "None.", now);
        insertStandup("backfill_check", null, 1L, 3L, today, "n/a", now);
        insertStandup("backfill_check", null, 1L, 4L, today, null, now);
        insertStandup("backfill_check", null, 1L, 5L, today.minusDays(30), "Old blocker", now);

        Flyway.configure().dataSource(dataSource).schemas("backfill_check").load().migrate();

        Integer count = jdbcTemplate.queryForObject("select count(*) from backfill_check.blockers", Integer.class);
        assertThat(count).isEqualTo(2);

        List<Map<String, Object>> recent = jdbcTemplate.queryForList(
                "select status, resolved_at, resolution_note from backfill_check.blockers where text = ?",
                "Waiting on API keys");
        assertThat(recent).hasSize(1);
        assertThat(recent.get(0).get("status")).isEqualTo("OPEN");
        assertThat(recent.get(0).get("resolved_at")).isNull();
        assertThat(recent.get(0).get("resolution_note")).isNull();

        List<Map<String, Object>> old = jdbcTemplate.queryForList(
                "select status, resolved_at, resolution_note from backfill_check.blockers where text = ?",
                "Old blocker");
        assertThat(old).hasSize(1);
        assertThat(old.get(0).get("status")).isEqualTo("RESOLVED");
        assertThat(old.get(0).get("resolved_at")).isNotNull();
        assertThat(old.get(0).get("resolution_note"))
                .isEqualTo("Closed automatically when the blocker board was introduced");
    }

    @Test
    void sqlBackfillRuleAgreesWithBlockerText() {
        Flyway.configure().dataSource(dataSource).schemas("backfill_rule").target("2").load().migrate();

        LocalDate today = jdbcTemplate.queryForObject("select current_date", LocalDate.class);
        Timestamp now = Timestamp.valueOf(LocalDateTime.now());
        for (int i = 0; i < SAMPLES.size(); i++) {
            long id = i + 1;
            insertStandup("backfill_rule", id, 1L, id, today, SAMPLES.get(i), now);
        }

        Flyway.configure().dataSource(dataSource).schemas("backfill_rule").load().migrate();

        for (int i = 0; i < SAMPLES.size(); i++) {
            long standupId = i + 1;
            String sample = SAMPLES.get(i);
            Integer created = jdbcTemplate.queryForObject(
                    "select count(*) from backfill_rule.blockers where standup_id = ?", Integer.class, standupId);
            assertThat(created > 0).as("sample [%s]", sample).isEqualTo(BlockerText.isBlocker(sample));
        }
    }

    private void insertStandup(String schema, Long id, long teamId, long userId, LocalDate date, String blockersText,
            Timestamp createdAt) {
        if (id == null) {
            jdbcTemplate.update(
                    "insert into " + schema + ".standups (team_id, user_id, date, blockers_text, created_at) values (?, ?, ?, ?, ?)",
                    teamId, userId, Date.valueOf(date), blockersText, createdAt);
        } else {
            jdbcTemplate.update(
                    "insert into " + schema + ".standups (id, team_id, user_id, date, blockers_text, created_at) values (?, ?, ?, ?, ?, ?)",
                    id, teamId, userId, Date.valueOf(date), blockersText, createdAt);
        }
    }
}
