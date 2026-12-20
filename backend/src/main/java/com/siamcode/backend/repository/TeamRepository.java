package com.siamcode.backend.repository;

import com.siamcode.backend.entity.Team;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;
import java.util.List;

@Repository
public interface TeamRepository extends JpaRepository<Team, Long> {
    List<Team> findByOwnerUserIdAndDeletedFalse(Long ownerUserId);

    List<Team> findByDeletedFalse();

    java.util.Optional<Team> findByInviteCodeAndDeletedFalse(String inviteCode);

    java.util.Optional<Team> findFirstByOwnerUserIdAndNameAndDeletedFalse(Long ownerUserId, String name);
}
