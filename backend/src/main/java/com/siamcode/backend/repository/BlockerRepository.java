package com.siamcode.backend.repository;

import com.siamcode.backend.entity.Blocker;
import com.siamcode.backend.entity.BlockerStatus;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;

@Repository
public interface BlockerRepository extends JpaRepository<Blocker, Long> {
    Optional<Blocker> findByStandupId(Long standupId);

    List<Blocker> findByTeamIdAndStatusOrderByReportedOnAscIdAsc(Long teamId, BlockerStatus status);

    List<Blocker> findTop100ByTeamIdAndStatusAndResolvedAtAfterOrderByResolvedAtDesc(Long teamId, BlockerStatus status,
            LocalDateTime after);
}
