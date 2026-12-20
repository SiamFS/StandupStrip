package com.siamcode.backend.repository;

import com.siamcode.backend.entity.Standup;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;
import java.time.LocalDate;
import java.util.List;
import java.util.Optional;

@Repository
public interface StandupRepository extends JpaRepository<Standup, Long> {
    List<Standup> findByTeamIdAndDate(Long teamId, LocalDate date);

    List<Standup> findByTeamIdAndDateBetween(Long teamId, LocalDate startDate, LocalDate endDate);

    Optional<Standup> findByTeamIdAndUserIdAndDate(Long teamId, Long userId, LocalDate date);

    @org.springframework.data.jpa.repository.Query("SELECT s.date, COUNT(s) FROM Standup s WHERE s.teamId = :teamId AND s.date >= :startDate GROUP BY s.date")
    List<Object[]> countDailyStandupsByTeamId(@org.springframework.data.repository.query.Param("teamId") Long teamId,
            @org.springframework.data.repository.query.Param("startDate") LocalDate startDate);

    @Modifying
    @Query("delete from Standup s where s.teamId = :teamId")
    void deleteByTeamId(@Param("teamId") Long teamId);
}
