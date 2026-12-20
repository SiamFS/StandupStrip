package com.siamcode.backend.repository;

import com.siamcode.backend.entity.WeeklySummary;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDate;
import java.util.List;
import java.util.Optional;

@Repository
public interface WeeklySummaryRepository extends JpaRepository<WeeklySummary, Long> {

    List<WeeklySummary> findByTeamIdOrderByWeekStartDateDesc(Long teamId);

    Optional<WeeklySummary> findByTeamIdAndWeekStartDate(Long teamId, LocalDate weekStartDate);

    Optional<WeeklySummary> findFirstByTeamIdOrderByWeekStartDateDesc(Long teamId);

    /** Marks a summary as emailed to the owner; runs in its own transaction, after the send succeeded. */
    @Modifying
    @Transactional
    @Query("update WeeklySummary w set w.sentToOwner = true where w.id = :id")
    int markSentToOwner(@Param("id") Long id);

    @Modifying
    @Query("delete from WeeklySummary w where w.teamId = :teamId")
    void deleteByTeamId(@Param("teamId") Long teamId);
}
