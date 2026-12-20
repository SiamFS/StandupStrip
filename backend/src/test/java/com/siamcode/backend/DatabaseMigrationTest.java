package com.siamcode.backend;

import com.siamcode.backend.support.TestcontainersConfiguration;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.jdbc.core.JdbcTemplate;

import java.sql.Date;
import java.sql.Timestamp;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

@SpringBootTest
@Import(TestcontainersConfiguration.class)
class DatabaseMigrationTest {

    @Autowired
    private JdbcTemplate jdbcTemplate;

    @Test
    void migrationsApplied() {
        List<String> versions = jdbcTemplate.queryForList(
                "select version from flyway_schema_history where success order by installed_rank",
                String.class);

        assertThat(versions).containsExactly("1", "2", "3", "4");
    }

    @Test
    void teamMemberIsUniquePerTeamAndUser() {
        long teamId = 1001L;
        long userId = 2001L;

        jdbcTemplate.update(
                "insert into team_members (team_id, user_id, role, status) values (?, ?, ?, ?)",
                teamId, userId, "MEMBER", "ACCEPTED");

        assertThatThrownBy(() -> jdbcTemplate.update(
                "insert into team_members (team_id, user_id, role, status) values (?, ?, ?, ?)",
                teamId, userId, "MEMBER", "ACCEPTED"))
                .isInstanceOf(DataIntegrityViolationException.class);
    }

    @Test
    void standupIsUniquePerTeamUserAndDate() {
        long teamId = 1002L;
        long userId = 2002L;
        Date date = Date.valueOf("2026-01-15");
        Timestamp createdAt = Timestamp.valueOf("2026-01-15 09:00:00");

        jdbcTemplate.update(
                "insert into standups (team_id, user_id, date, created_at) values (?, ?, ?, ?)",
                teamId, userId, date, createdAt);

        assertThatThrownBy(() -> jdbcTemplate.update(
                "insert into standups (team_id, user_id, date, created_at) values (?, ?, ?, ?)",
                teamId, userId, date, createdAt))
                .isInstanceOf(DataIntegrityViolationException.class);
    }

    @Test
    void standupSummaryIsUniquePerTeamAndDate() {
        long teamId = 1003L;
        Date date = Date.valueOf("2026-01-15");
        Timestamp createdAt = Timestamp.valueOf("2026-01-15 18:00:00");

        jdbcTemplate.update(
                "insert into standup_summaries (team_id, date, created_at, generated_by_ai) values (?, ?, ?, ?)",
                teamId, date, createdAt, true);

        assertThatThrownBy(() -> jdbcTemplate.update(
                "insert into standup_summaries (team_id, date, created_at, generated_by_ai) values (?, ?, ?, ?)",
                teamId, date, createdAt, true))
                .isInstanceOf(DataIntegrityViolationException.class);
    }

    @Test
    void weeklySummaryIsUniquePerTeamAndWeek() {
        long teamId = 1004L;
        Date weekStartDate = Date.valueOf("2026-01-12");
        Date weekEndDate = Date.valueOf("2026-01-18");
        Timestamp createdAt = Timestamp.valueOf("2026-01-18 18:00:00");

        jdbcTemplate.update(
                "insert into weekly_summaries (team_id, week_start_date, week_end_date, created_at, sent_to_owner) values (?, ?, ?, ?, ?)",
                teamId, weekStartDate, weekEndDate, createdAt, false);

        assertThatThrownBy(() -> jdbcTemplate.update(
                "insert into weekly_summaries (team_id, week_start_date, week_end_date, created_at, sent_to_owner) values (?, ?, ?, ?, ?)",
                teamId, weekStartDate, weekEndDate, createdAt, false))
                .isInstanceOf(DataIntegrityViolationException.class);
    }
}
