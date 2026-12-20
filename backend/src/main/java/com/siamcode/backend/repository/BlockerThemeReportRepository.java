package com.siamcode.backend.repository;

import com.siamcode.backend.entity.BlockerThemeReport;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;
import java.util.Optional;

@Repository
public interface BlockerThemeReportRepository extends JpaRepository<BlockerThemeReport, Long> {
    Optional<BlockerThemeReport> findByTeamId(Long teamId);

    @Modifying
    @Query("delete from BlockerThemeReport r where r.teamId = :teamId")
    void deleteByTeamId(@Param("teamId") Long teamId);
}
