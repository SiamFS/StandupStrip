package com.siamcode.backend.service;

import com.siamcode.backend.dto.request.CreateStandupRequest;
import com.siamcode.backend.dto.response.StandupResponse;
import com.siamcode.backend.entity.Blocker;
import com.siamcode.backend.entity.Standup;
import com.siamcode.backend.entity.Team;
import com.siamcode.backend.entity.User;
import com.siamcode.backend.exception.BadRequestException;
import com.siamcode.backend.repository.TeamRepository;
import com.siamcode.backend.exception.ResourceNotFoundException;
import com.siamcode.backend.exception.ForbiddenException;
import com.siamcode.backend.repository.StandupRepository;
import com.siamcode.backend.repository.UserRepository;
import com.siamcode.backend.util.EntityMapper;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import java.time.Clock;
import java.time.LocalDate;
import java.util.List;
import java.util.stream.Collectors;

@Service
@RequiredArgsConstructor
@Slf4j
public class StandupService {

    private final StandupRepository standupRepository;
    private final UserRepository userRepository;
    private final TeamService teamService;
    private final TeamRepository teamRepository;
    private final EmailService emailService;
    private final EntityMapper entityMapper;
    private final BlockerService blockerService;
    private final Clock clock;

    @Transactional
    public StandupResponse createStandup(Long teamId, Long userId, CreateStandupRequest request) {
        // Verify user is a team member
        if (!teamService.isTeamMember(userId, teamId)) {
            throw new ForbiddenException("You are not a member of this team");
        }

        LocalDate today = LocalDate.now(clock);

        // Check if standup already exists for today
        if (standupRepository.findByTeamIdAndUserIdAndDate(teamId, userId, today).isPresent()) {
            throw new BadRequestException("Standup already submitted for today");
        }

        Standup standup = new Standup();
        standup.setTeamId(teamId);
        standup.setUserId(userId);
        standup.setDate(today);
        standup.setYesterdayText(request.getYesterdayText());
        standup.setTodayText(request.getTodayText());
        standup.setBlockersText(request.getBlockersText());

        Standup savedStandup = standupRepository.save(standup);
        String userName = getUserName(userId);

        blockerService.syncFromStandup(savedStandup)
                .ifPresent(blocker -> sendBlockerAlert(savedStandup.getTeamId(), savedStandup.getUserId(), userName,
                        blocker));

        return entityMapper.toStandupResponse(savedStandup, userName);
    }

    @Transactional
    public StandupResponse updateStandup(Long standupId, Long currentUserId, CreateStandupRequest request) {
        Standup standup = standupRepository.findById(standupId)
                .orElseThrow(() -> new ResourceNotFoundException("Standup not found with id: " + standupId));

        // Only owner can update
        if (!standup.getUserId().equals(currentUserId)) {
            throw new ForbiddenException("You can only update your own standups");
        }

        // Only allow updates on the same day
        if (!standup.getDate().equals(LocalDate.now(clock))) {
            throw new BadRequestException("Can only update today's standup");
        }

        standup.setYesterdayText(request.getYesterdayText());
        standup.setTodayText(request.getTodayText());
        standup.setBlockersText(request.getBlockersText());

        Standup updatedStandup = standupRepository.save(standup);
        String userName = getUserName(currentUserId);

        blockerService.syncFromStandup(updatedStandup)
                .ifPresent(blocker -> sendBlockerAlert(updatedStandup.getTeamId(), updatedStandup.getUserId(),
                        userName, blocker));

        return entityMapper.toStandupResponse(updatedStandup, userName);
    }

    public List<StandupResponse> getStandupsByTeamAndDate(Long teamId, LocalDate date, Long currentUserId) {
        // Verify user is a team member
        if (!teamService.isTeamMember(currentUserId, teamId)) {
            throw new ForbiddenException("You are not a member of this team");
        }

        return standupRepository.findByTeamIdAndDate(teamId, date).stream()
                .map(standup -> {
                    String userName = getUserName(standup.getUserId());
                    return entityMapper.toStandupResponse(standup, userName);
                })
                .collect(Collectors.toList());
    }

    public List<StandupResponse> getStandupsByDateRange(Long teamId, LocalDate startDate, LocalDate endDate,
            Long currentUserId) {
        // Verify user is a team member
        if (!teamService.isTeamMember(currentUserId, teamId)) {
            throw new ForbiddenException("You are not a member of this team");
        }

        if (startDate.isAfter(endDate)) {
            throw new BadRequestException("Start date must be before or equal to end date");
        }

        return standupRepository.findByTeamIdAndDateBetween(teamId, startDate, endDate).stream()
                .map(standup -> {
                    String userName = getUserName(standup.getUserId());
                    return entityMapper.toStandupResponse(standup, userName);
                })
                .collect(Collectors.toList());
    }

    @Transactional
    public void deleteStandup(Long standupId, Long currentUserId) {
        Standup standup = standupRepository.findById(standupId)
                .orElseThrow(() -> new ResourceNotFoundException("Standup not found with id: " + standupId));

        // Only owner can delete
        if (!standup.getUserId().equals(currentUserId)) {
            throw new ForbiddenException("You can only delete your own standups");
        }

        blockerService.removeForStandup(standup.getId());
        standupRepository.delete(standup);
    }

    private void sendBlockerAlert(Long teamId, Long reporterId, String reporterName, Blocker blocker) {
        try {
            Team team = teamRepository.findById(teamId).orElse(null);
            if (team == null || reporterId.equals(team.getOwnerUserId())) {
                return;
            }
            User owner = userRepository.findById(team.getOwnerUserId()).orElse(null);
            if (owner == null) {
                return;
            }
            emailService.sendBlockerAlert(owner.getEmail(), reporterName, team.getName(), blocker.getText(), teamId);
        } catch (Exception e) {
            log.warn("Failed to send blocker alert for team {}: {}", teamId, e.getClass().getSimpleName());
        }
    }

    public List<Standup> getStandupsForSummary(Long teamId, LocalDate date) {
        return standupRepository.findByTeamIdAndDate(teamId, date);
    }

    public java.util.List<com.siamcode.backend.dto.response.HeatmapStatsResponse> getHeatmapStats(Long teamId,
            Long currentUserId) {
        // Verify user is a team member
        if (!teamService.isTeamMember(currentUserId, teamId)) {
            throw new ForbiddenException("You are not a member of this team");
        }

        LocalDate oneYearAgo = LocalDate.now(clock).minusYears(1);
        List<Object[]> dailyCounts = standupRepository.countDailyStandupsByTeamId(teamId, oneYearAgo);

        return dailyCounts.stream()
                .map(row -> {
                    LocalDate date = (LocalDate) row[0];
                    Long count = (Long) row[1];
                    int level = calculateLevel(count);
                    return new com.siamcode.backend.dto.response.HeatmapStatsResponse(date, count, level);
                })
                .collect(Collectors.toList());
    }

    private int calculateLevel(Long count) {
        if (count <= 0)
            return 0;
        if (count <= 2)
            return 1;
        if (count <= 5)
            return 2;
        if (count <= 8)
            return 3;
        return 4;
    }

    private String getUserName(Long userId) {
        User user = userRepository.findById(userId)
                .orElseThrow(() -> new ResourceNotFoundException("User not found"));
        return user.getName();
    }
}
