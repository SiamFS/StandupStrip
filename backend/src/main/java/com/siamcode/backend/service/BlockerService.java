package com.siamcode.backend.service;

import com.siamcode.backend.dto.response.BlockerResponse;
import com.siamcode.backend.entity.Blocker;
import com.siamcode.backend.entity.BlockerStatus;
import com.siamcode.backend.entity.Standup;
import com.siamcode.backend.entity.Team;
import com.siamcode.backend.entity.User;
import com.siamcode.backend.exception.BadRequestException;
import com.siamcode.backend.exception.ForbiddenException;
import com.siamcode.backend.exception.ResourceNotFoundException;
import com.siamcode.backend.repository.BlockerRepository;
import com.siamcode.backend.repository.TeamRepository;
import com.siamcode.backend.repository.UserRepository;
import com.siamcode.backend.util.BlockerText;
import com.siamcode.backend.util.EntityMapper;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import java.time.Clock;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.temporal.ChronoUnit;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.stream.Collectors;

@Service
@RequiredArgsConstructor
@Slf4j
public class BlockerService {

    private final BlockerRepository blockerRepository;
    private final TeamRepository teamRepository;
    private final TeamService teamService;
    private final UserRepository userRepository;
    private final EntityMapper entityMapper;
    private final Clock clock;

    /**
     * Keeps the standup's blocker in step with its blocker text. Returns the blocker that was newly
     * opened (so the caller can alert the owner), or empty when no new blocker was opened.
     */
    @Transactional
    public Optional<Blocker> syncFromStandup(Standup standup) {
        String text = standup.getBlockersText();
        Optional<Blocker> existing = blockerRepository.findByStandupId(standup.getId());

        if (BlockerText.isBlocker(text)) {
            String trimmed = text.strip();
            if (existing.isEmpty()) {
                return Optional.of(blockerRepository.save(newBlocker(standup, trimmed)));
            }
            Blocker blocker = existing.get();
            if (blocker.getStatus() == BlockerStatus.OPEN) {
                if (!trimmed.equals(blocker.getText())) {
                    blocker.setText(trimmed);
                    blockerRepository.save(blocker);
                }
                return Optional.empty();
            }
            if (BlockerText.normalize(trimmed).equals(BlockerText.normalize(blocker.getText()))) {
                return Optional.empty();
            }
            blocker.setStandupId(null);
            blockerRepository.saveAndFlush(blocker);
            return Optional.of(blockerRepository.save(newBlocker(standup, trimmed)));
        }

        existing.ifPresent(blocker -> {
            if (blocker.getStatus() == BlockerStatus.OPEN) {
                blockerRepository.delete(blocker);
            }
        });
        return Optional.empty();
    }

    /** Called before a standup is deleted: its open blocker goes, a resolved one is kept without the link. */
    @Transactional
    public void removeForStandup(Long standupId) {
        blockerRepository.findByStandupId(standupId).ifPresent(blocker -> {
            if (blocker.getStatus() == BlockerStatus.OPEN) {
                blockerRepository.delete(blocker);
            } else {
                blocker.setStandupId(null);
                blockerRepository.save(blocker);
            }
        });
    }

    public List<BlockerResponse> getTeamBlockers(Long teamId, String status, Long currentUserId) {
        requireMemberOfActiveTeam(teamId, currentUserId);

        BlockerStatus parsedStatus;
        if (status == null || status.isBlank()) {
            parsedStatus = BlockerStatus.OPEN;
        } else {
            try {
                parsedStatus = BlockerStatus.valueOf(status.trim().toUpperCase(Locale.ROOT));
            } catch (IllegalArgumentException e) {
                throw new BadRequestException("Status must be OPEN or RESOLVED");
            }
        }

        List<Blocker> blockers = parsedStatus == BlockerStatus.OPEN
                ? blockerRepository.findByTeamIdAndStatusOrderByReportedOnAscIdAsc(teamId, BlockerStatus.OPEN)
                : blockerRepository.findTop100ByTeamIdAndStatusAndResolvedAtAfterOrderByResolvedAtDesc(teamId,
                        BlockerStatus.RESOLVED, LocalDateTime.now(clock).minusDays(30));
        return toResponses(blockers);
    }

    @Transactional
    public BlockerResponse resolve(Long blockerId, String note, Long currentUserId) {
        Blocker blocker = blockerRepository.findById(blockerId)
                .orElseThrow(() -> new ResourceNotFoundException("Blocker not found"));
        Team team = requireMemberOfActiveTeam(blocker.getTeamId(), currentUserId);
        requireCanChange(blocker, team, currentUserId);
        if (blocker.getStatus() == BlockerStatus.RESOLVED) {
            throw new BadRequestException("Blocker is already resolved");
        }

        String trimmed = note == null ? null : note.trim();
        blocker.setStatus(BlockerStatus.RESOLVED);
        blocker.setResolvedAt(LocalDateTime.now(clock).truncatedTo(ChronoUnit.MICROS));
        blocker.setResolvedByUserId(currentUserId);
        blocker.setResolutionNote(trimmed == null || trimmed.isEmpty() ? null : trimmed);
        blockerRepository.save(blocker);

        return toResponses(List.of(blocker)).get(0);
    }

    @Transactional
    public BlockerResponse reopen(Long blockerId, Long currentUserId) {
        Blocker blocker = blockerRepository.findById(blockerId)
                .orElseThrow(() -> new ResourceNotFoundException("Blocker not found"));
        Team team = requireMemberOfActiveTeam(blocker.getTeamId(), currentUserId);
        requireCanChange(blocker, team, currentUserId);
        if (blocker.getStatus() == BlockerStatus.OPEN) {
            throw new BadRequestException("Blocker is already open");
        }

        blocker.setStatus(BlockerStatus.OPEN);
        blocker.setResolvedAt(null);
        blocker.setResolvedByUserId(null);
        blocker.setResolutionNote(null);
        blockerRepository.save(blocker);

        return toResponses(List.of(blocker)).get(0);
    }

    private Blocker newBlocker(Standup standup, String trimmedText) {
        Blocker blocker = new Blocker();
        blocker.setTeamId(standup.getTeamId());
        blocker.setStandupId(standup.getId());
        blocker.setReportedByUserId(standup.getUserId());
        blocker.setText(trimmedText);
        blocker.setReportedOn(standup.getDate());
        blocker.setStatus(BlockerStatus.OPEN);
        return blocker;
    }

    Team requireMemberOfActiveTeam(Long teamId, Long userId) {
        Team team = teamRepository.findById(teamId)
                .orElseThrow(() -> new ResourceNotFoundException("Team not found"));
        if (team.isDeleted()) {
            throw new ResourceNotFoundException("Team has been deleted");
        }
        if (!teamService.isTeamMember(userId, teamId)) {
            throw new ForbiddenException("You are not a member of this team");
        }
        return team;
    }

    private void requireCanChange(Blocker blocker, Team team, Long currentUserId) {
        if (!currentUserId.equals(blocker.getReportedByUserId())
                && !team.getOwnerUserId().equals(currentUserId)) {
            throw new ForbiddenException("Only the reporter or the team owner can change this blocker");
        }
    }

    private List<BlockerResponse> toResponses(List<Blocker> blockers) {
        Set<Long> userIds = new HashSet<>();
        for (Blocker blocker : blockers) {
            if (blocker.getReportedByUserId() != null) {
                userIds.add(blocker.getReportedByUserId());
            }
            if (blocker.getResolvedByUserId() != null) {
                userIds.add(blocker.getResolvedByUserId());
            }
        }
        Map<Long, String> names = userRepository.findAllById(userIds).stream()
                .collect(Collectors.toMap(User::getId, User::getName, (existing, replacement) -> existing));
        LocalDate today = LocalDate.now(clock);
        return blockers.stream()
                .map(blocker -> entityMapper.toBlockerResponse(
                        blocker,
                        names.getOrDefault(blocker.getReportedByUserId(), "Former member"),
                        blocker.getResolvedByUserId() == null ? null
                                : names.getOrDefault(blocker.getResolvedByUserId(), "Former member"),
                        today))
                .collect(Collectors.toList());
    }
}
