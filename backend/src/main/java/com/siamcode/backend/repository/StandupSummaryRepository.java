package com.siamcode.backend.repository;

import com.siamcode.backend.entity.StandupSummary;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;
import java.time.LocalDate;
import java.util.List;
import java.util.Optional;

@Repository
public interface StandupSummaryRepository extends JpaRepository<StandupSummary, Long> {
    Optional<StandupSummary> findByTeamIdAndDate(Long teamId, LocalDate date);

    List<StandupSummary> findByTeamIdAndDateBetween(Long teamId, LocalDate startDate, LocalDate endDate);

    @Modifying
    @Query("delete from StandupSummary s where s.teamId = :teamId")
    void deleteByTeamId(@Param("teamId") Long teamId);
}
