package com.siamcode.backend.service;

import com.siamcode.backend.dto.response.StandupSummaryResponse;
import com.siamcode.backend.entity.Standup;
import com.siamcode.backend.entity.StandupSummary;
import com.siamcode.backend.exception.BadRequestException;
import com.siamcode.backend.exception.ResourceNotFoundException;
import com.siamcode.backend.exception.UnauthorizedException;
import com.siamcode.backend.repository.StandupSummaryRepository;
import com.siamcode.backend.service.ai.AiSummary;
import com.siamcode.backend.util.EntityMapper;
import org.springframework.stereotype.Service;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;
import java.time.LocalDate;
import java.util.List;
import java.util.stream.Collectors;

@Service
public class StandupSummaryService {

    private final StandupSummaryRepository standupSummaryRepository;
    private final StandupService standupService;
    private final AIService aiService;
    private final TeamService teamService;
    private final EntityMapper entityMapper;
    private final TransactionTemplate transactionTemplate;

    public StandupSummaryService(StandupSummaryRepository standupSummaryRepository, StandupService standupService,
            AIService aiService, TeamService teamService, EntityMapper entityMapper,
            PlatformTransactionManager transactionManager) {
        this.standupSummaryRepository = standupSummaryRepository;
        this.standupService = standupService;
        this.aiService = aiService;
        this.teamService = teamService;
        this.entityMapper = entityMapper;
        this.transactionTemplate = new TransactionTemplate(transactionManager);
    }

    /**
     * Generates (or regenerates) the team's summary for a date. The AI call runs outside
     * any database transaction, so no connection is held while the provider answers; only
     * the replace step (delete the old summary, insert the new one) is transactional.
     */
    public StandupSummaryResponse generateSummary(Long teamId, LocalDate date, Long currentUserId) {
        // Verify user is a team member
        if (!teamService.isTeamMember(currentUserId, teamId)) {
            throw new UnauthorizedException("You are not a member of this team");
        }

        // Get all standups for this team and date
        List<Standup> standups = standupService.getStandupsForSummary(teamId, date);

        if (standups.isEmpty()) {
            throw new BadRequestException("No standups found for this team and date");
        }

        AiSummary aiSummary = aiService.summarizeDaily(standups);

        StandupSummary savedSummary = transactionTemplate.execute(status -> {
            // Replace the existing summary, if any (regeneration after standups changed)
            standupSummaryRepository.findByTeamIdAndDate(teamId, date)
                    .ifPresent(standupSummaryRepository::delete);

            StandupSummary summary = new StandupSummary();
            summary.setTeamId(teamId);
            summary.setDate(date);
            summary.setSummaryText(aiSummary.text());
            summary.setGeneratedByAi(aiSummary.isAi());
            summary.setAiModel(aiSummary.model());
            return standupSummaryRepository.save(summary);
        });
        return entityMapper.toStandupSummaryResponse(savedSummary);
    }

    public StandupSummaryResponse getSummaryByTeamAndDate(Long teamId, LocalDate date, Long currentUserId) {
        // Verify user is a team member
        if (!teamService.isTeamMember(currentUserId, teamId)) {
            throw new UnauthorizedException("You are not a member of this team");
        }

        // Return null if no summary exists (instead of throwing 404)
        return standupSummaryRepository.findByTeamIdAndDate(teamId, date)
                .map(entityMapper::toStandupSummaryResponse)
                .orElse(null);
    }

    public List<StandupSummaryResponse> getSummariesByDateRange(Long teamId, LocalDate startDate, LocalDate endDate,
            Long currentUserId) {
        // Verify user is a team member
        if (!teamService.isTeamMember(currentUserId, teamId)) {
            throw new UnauthorizedException("You are not a member of this team");
        }

        if (startDate.isAfter(endDate)) {
            throw new BadRequestException("Start date must be before or equal to end date");
        }

        return standupSummaryRepository.findByTeamIdAndDateBetween(teamId, startDate, endDate).stream()
                .map(entityMapper::toStandupSummaryResponse)
                .collect(Collectors.toList());
    }
}
