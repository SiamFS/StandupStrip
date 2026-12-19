package com.siamcode.backend.repository;

import com.siamcode.backend.entity.BlockerThemeReport;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;
import java.util.Optional;

@Repository
public interface BlockerThemeReportRepository extends JpaRepository<BlockerThemeReport, Long> {
    Optional<BlockerThemeReport> findByTeamId(Long teamId);
}
