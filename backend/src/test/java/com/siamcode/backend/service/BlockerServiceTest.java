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
import com.siamcode.backend.util.EntityMapper;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;

import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.util.List;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

class BlockerServiceTest {

    private static final long TEAM = 5L;
    private static final long OWNER = 1L;
    private static final long REPORTER = 9L;
    private static final long OTHER = 10L;
    private static final Clock CLOCK = Clock.fixed(Instant.parse("2026-12-19T18:30:00Z"),
            ZoneId.of("Asia/Dhaka"));

    private final BlockerRepository blockerRepository = mock(BlockerRepository.class);
    private final TeamRepository teamRepository = mock(TeamRepository.class);
    private final TeamService teamService = mock(TeamService.class);
    private final UserRepository userRepository = mock(UserRepository.class);
    private final BlockerService service = new BlockerService(blockerRepository, teamRepository, teamService,
            userRepository, new EntityMapper(), CLOCK);

    @Test
    void opensNewBlockerWhenTextReportsABlocker() {
        Standup standup = standup(100L, REPORTER, "  Waiting on API keys  ", LocalDate.now(CLOCK));
        when(blockerRepository.findByStandupId(100L)).thenReturn(Optional.empty());
        when(blockerRepository.save(any(Blocker.class))).thenAnswer(invocation -> invocation.getArgument(0));

        Optional<Blocker> opened = service.syncFromStandup(standup);

        assertThat(opened).isPresent();
        Blocker saved = opened.get();
        assertThat(saved.getStatus()).isEqualTo(BlockerStatus.OPEN);
        assertThat(saved.getTeamId()).isEqualTo(TEAM);
        assertThat(saved.getStandupId()).isEqualTo(100L);
        assertThat(saved.getReportedByUserId()).isEqualTo(REPORTER);
        assertThat(saved.getText()).isEqualTo("Waiting on API keys");
        assertThat(saved.getReportedOn()).isEqualTo(standup.getDate());
    }

    @Test
    void noneOpensNothing() {
        Standup standup = standup(100L, REPORTER, "None", LocalDate.now(CLOCK));
        when(blockerRepository.findByStandupId(100L)).thenReturn(Optional.empty());

        assertThat(service.syncFromStandup(standup)).isEmpty();
        verify(blockerRepository, never()).save(any());
    }

    @Test
    void openBlockerTextIsUpdatedWithoutNewBlocker() {
        Standup standup = standup(100L, REPORTER, "Waiting on the deploy", LocalDate.now(CLOCK));
        Blocker existing = blocker(50L, BlockerStatus.OPEN, "Waiting on API keys", REPORTER, LocalDate.now(CLOCK));
        when(blockerRepository.findByStandupId(100L)).thenReturn(Optional.of(existing));

        Optional<Blocker> opened = service.syncFromStandup(standup);

        assertThat(opened).isEmpty();
        assertThat(existing.getText()).isEqualTo("Waiting on the deploy");
        verify(blockerRepository).save(existing);
        verify(blockerRepository, never()).saveAndFlush(any());
    }

    @Test
    void clearedTextDeletesOpenBlocker() {
        Standup standup = standup(100L, REPORTER, "None", LocalDate.now(CLOCK));
        Blocker existing = blocker(50L, BlockerStatus.OPEN, "Waiting on API keys", REPORTER, LocalDate.now(CLOCK));
        when(blockerRepository.findByStandupId(100L)).thenReturn(Optional.of(existing));

        assertThat(service.syncFromStandup(standup)).isEmpty();
        verify(blockerRepository).delete(existing);
        verify(blockerRepository, never()).save(any());
    }

    @Test
    void resolvedBlockerUntouchedWhenTextIsUnchanged() {
        LocalDate today = LocalDate.now(CLOCK);
        Standup standup = standup(100L, REPORTER, "  Waiting on API keys. ", today);
        Blocker existing = blocker(50L, BlockerStatus.RESOLVED, "Waiting on API keys", REPORTER, today);
        existing.setStandupId(100L);
        when(blockerRepository.findByStandupId(100L)).thenReturn(Optional.of(existing));

        assertThat(service.syncFromStandup(standup)).isEmpty();

        assertThat(existing.getStandupId()).isEqualTo(100L);
        verify(blockerRepository, never()).save(any());
        verify(blockerRepository, never()).saveAndFlush(any());
        verify(blockerRepository, never()).delete(any());
    }

    @Test
    void resolvedBlockerUntouchedWhenTextClears() {
        LocalDate today = LocalDate.now(CLOCK);
        Standup standup = standup(100L, REPORTER, "None", today);
        Blocker existing = blocker(50L, BlockerStatus.RESOLVED, "Waiting on API keys", REPORTER, today);
        existing.setStandupId(100L);
        when(blockerRepository.findByStandupId(100L)).thenReturn(Optional.of(existing));

        assertThat(service.syncFromStandup(standup)).isEmpty();

        assertThat(existing.getStandupId()).isEqualTo(100L);
        verify(blockerRepository, never()).save(any());
        verify(blockerRepository, never()).delete(any());
    }

    @Test
    void resolvedBlockerWithDifferentTextIsUnlinkedAndNewOneOpened() {
        LocalDate today = LocalDate.now(CLOCK);
        Standup standup = standup(100L, REPORTER, "New blocker", today);
        Blocker existing = blocker(50L, BlockerStatus.RESOLVED, "Old blocker", REPORTER, today.minusDays(2));
        existing.setStandupId(100L);
        when(blockerRepository.findByStandupId(100L)).thenReturn(Optional.of(existing));
        when(blockerRepository.save(any(Blocker.class))).thenAnswer(invocation -> invocation.getArgument(0));

        Optional<Blocker> opened = service.syncFromStandup(standup);

        assertThat(existing.getStandupId()).isNull();
        verify(blockerRepository).saveAndFlush(existing);
        assertThat(opened).isPresent();
        ArgumentCaptor<Blocker> captor = ArgumentCaptor.forClass(Blocker.class);
        verify(blockerRepository).save(captor.capture());
        Blocker created = captor.getValue();
        assertThat(created.getId()).isNull();
        assertThat(created.getStandupId()).isEqualTo(100L);
        assertThat(created.getText()).isEqualTo("New blocker");
        assertThat(created.getStatus()).isEqualTo(BlockerStatus.OPEN);
    }

    @Test
    void removeForStandupDeletesOpenBlocker() {
        Blocker existing = blocker(50L, BlockerStatus.OPEN, "Waiting on API keys", REPORTER, LocalDate.now(CLOCK));
        existing.setStandupId(100L);
        when(blockerRepository.findByStandupId(100L)).thenReturn(Optional.of(existing));

        service.removeForStandup(100L);

        verify(blockerRepository).delete(existing);
    }

    @Test
    void removeForStandupUnlinksResolvedBlocker() {
        Blocker existing = blocker(50L, BlockerStatus.RESOLVED, "Waiting on API keys", REPORTER, LocalDate.now(CLOCK));
        existing.setStandupId(100L);
        when(blockerRepository.findByStandupId(100L)).thenReturn(Optional.of(existing));

        service.removeForStandup(100L);

        assertThat(existing.getStandupId()).isNull();
        verify(blockerRepository).save(existing);
        verify(blockerRepository, never()).delete(any());
    }

    @Test
    void resolveByReporterMarksResolvedWithTrimmedNote() {
        LocalDate today = LocalDate.now(CLOCK);
        Blocker blocker = blocker(50L, BlockerStatus.OPEN, "Waiting on API keys", REPORTER, today.minusDays(2));
        when(blockerRepository.findById(50L)).thenReturn(Optional.of(blocker));
        teamWithOwner(OWNER);
        member(REPORTER);
        when(userRepository.findAllById(any())).thenReturn(List.of(user(REPORTER, "Sam")));

        BlockerResponse response = service.resolve(50L, "  Fixed in release 2  ", REPORTER);

        assertThat(blocker.getStatus()).isEqualTo(BlockerStatus.RESOLVED);
        assertThat(blocker.getResolvedByUserId()).isEqualTo(REPORTER);
        assertThat(blocker.getResolvedAt()).isNotNull();
        assertThat(blocker.getResolutionNote()).isEqualTo("Fixed in release 2");
        assertThat(response.status()).isEqualTo("RESOLVED");
        assertThat(response.resolvedByUserId()).isEqualTo(REPORTER);
        assertThat(response.resolvedByName()).isEqualTo("Sam");
        assertThat(response.reportedByName()).isEqualTo("Sam");
        assertThat(response.resolutionNote()).isEqualTo("Fixed in release 2");
        assertThat(response.ageDays()).isEqualTo(2);
        verify(blockerRepository).save(blocker);
    }

    @Test
    void resolveWithBlankNoteStoresNullNote() {
        Blocker blocker = blocker(50L, BlockerStatus.OPEN, "Waiting on API keys", REPORTER, LocalDate.now(CLOCK));
        when(blockerRepository.findById(50L)).thenReturn(Optional.of(blocker));
        teamWithOwner(OWNER);
        member(REPORTER);

        BlockerResponse response = service.resolve(50L, "   ", REPORTER);

        assertThat(blocker.getResolutionNote()).isNull();
        assertThat(response.resolutionNote()).isNull();
    }

    @Test
    void resolveByOwnerMarksResolved() {
        Blocker blocker = blocker(50L, BlockerStatus.OPEN, "Waiting on API keys", REPORTER, LocalDate.now(CLOCK));
        when(blockerRepository.findById(50L)).thenReturn(Optional.of(blocker));
        teamWithOwner(OWNER);
        member(OWNER);
        when(userRepository.findAllById(any())).thenReturn(List.of(user(REPORTER, "Sam"), user(OWNER, "Olga")));

        BlockerResponse response = service.resolve(50L, "Handled", OWNER);

        assertThat(blocker.getStatus()).isEqualTo(BlockerStatus.RESOLVED);
        assertThat(response.resolvedByUserId()).isEqualTo(OWNER);
        assertThat(response.resolvedByName()).isEqualTo("Olga");
        assertThat(response.reportedByName()).isEqualTo("Sam");
    }

    @Test
    void resolveByAnotherMemberIsForbidden() {
        Blocker blocker = blocker(50L, BlockerStatus.OPEN, "Waiting on API keys", REPORTER, LocalDate.now(CLOCK));
        when(blockerRepository.findById(50L)).thenReturn(Optional.of(blocker));
        teamWithOwner(OWNER);
        member(OTHER);

        assertThatThrownBy(() -> service.resolve(50L, "Fixed", OTHER))
                .isInstanceOf(ForbiddenException.class)
                .hasMessage("Only the reporter or the team owner can change this blocker");

        verify(blockerRepository, never()).save(any());
    }

    @Test
    void resolveByNonMemberIsForbidden() {
        Blocker blocker = blocker(50L, BlockerStatus.OPEN, "Waiting on API keys", REPORTER, LocalDate.now(CLOCK));
        when(blockerRepository.findById(50L)).thenReturn(Optional.of(blocker));
        teamWithOwner(OWNER);
        when(teamService.isTeamMember(OTHER, TEAM)).thenReturn(false);

        assertThatThrownBy(() -> service.resolve(50L, "Fixed", OTHER))
                .isInstanceOf(ForbiddenException.class)
                .hasMessage("You are not a member of this team");

        verify(blockerRepository, never()).save(any());
    }

    @Test
    void resolveOnDeletedTeamIsNotFound() {
        Blocker blocker = blocker(50L, BlockerStatus.OPEN, "Waiting on API keys", REPORTER, LocalDate.now(CLOCK));
        when(blockerRepository.findById(50L)).thenReturn(Optional.of(blocker));
        Team team = teamWithOwner(OWNER);
        team.setDeleted(true);

        assertThatThrownBy(() -> service.resolve(50L, "Fixed", REPORTER))
                .isInstanceOf(ResourceNotFoundException.class)
                .hasMessage("Team has been deleted");

        verifyNoInteractions(teamService);
    }

    @Test
    void resolveUnknownBlockerIsNotFound() {
        when(blockerRepository.findById(50L)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> service.resolve(50L, "Fixed", REPORTER))
                .isInstanceOf(ResourceNotFoundException.class)
                .hasMessage("Blocker not found");
    }

    @Test
    void resolveAlreadyResolvedBlockerIsBadRequest() {
        Blocker blocker = blocker(50L, BlockerStatus.RESOLVED, "Waiting on API keys", REPORTER, LocalDate.now(CLOCK));
        when(blockerRepository.findById(50L)).thenReturn(Optional.of(blocker));
        teamWithOwner(OWNER);
        member(REPORTER);

        assertThatThrownBy(() -> service.resolve(50L, "Fixed again", REPORTER))
                .isInstanceOf(BadRequestException.class)
                .hasMessage("Blocker is already resolved");

        verify(blockerRepository, never()).save(any());
    }

    @Test
    void reopenClearsResolutionFields() {
        Blocker blocker = blocker(50L, BlockerStatus.RESOLVED, "Waiting on API keys", REPORTER, LocalDate.now(CLOCK));
        blocker.setResolvedAt(LocalDateTime.now(CLOCK).minusHours(2));
        blocker.setResolvedByUserId(OWNER);
        blocker.setResolutionNote("Fixed");
        when(blockerRepository.findById(50L)).thenReturn(Optional.of(blocker));
        teamWithOwner(OWNER);
        member(REPORTER);
        when(userRepository.findAllById(any())).thenReturn(List.of(user(REPORTER, "Sam")));

        BlockerResponse response = service.reopen(50L, REPORTER);

        assertThat(blocker.getStatus()).isEqualTo(BlockerStatus.OPEN);
        assertThat(blocker.getResolvedAt()).isNull();
        assertThat(blocker.getResolvedByUserId()).isNull();
        assertThat(blocker.getResolutionNote()).isNull();
        assertThat(response.status()).isEqualTo("OPEN");
        assertThat(response.resolvedAt()).isNull();
        assertThat(response.resolvedByUserId()).isNull();
        assertThat(response.resolvedByName()).isNull();
        assertThat(response.resolutionNote()).isNull();
        verify(blockerRepository).save(blocker);
    }

    @Test
    void reopenOpenBlockerIsBadRequest() {
        Blocker blocker = blocker(50L, BlockerStatus.OPEN, "Waiting on API keys", REPORTER, LocalDate.now(CLOCK));
        when(blockerRepository.findById(50L)).thenReturn(Optional.of(blocker));
        teamWithOwner(OWNER);
        member(REPORTER);

        assertThatThrownBy(() -> service.reopen(50L, REPORTER))
                .isInstanceOf(BadRequestException.class)
                .hasMessage("Blocker is already open");

        verify(blockerRepository, never()).save(any());
    }

    @Test
    void ageUsesAppZoneDate() {
        teamWithOwner(OWNER);
        member(OTHER);
        Blocker blocker = blocker(50L, BlockerStatus.OPEN, "Waiting on API keys", REPORTER,
                LocalDate.of(2026, 12, 18));
        when(blockerRepository.findByTeamIdAndStatusOrderByReportedOnAscIdAsc(TEAM, BlockerStatus.OPEN))
                .thenReturn(List.of(blocker));
        when(userRepository.findAllById(any())).thenReturn(List.of(user(REPORTER, "Sam")));

        List<BlockerResponse> responses = service.getTeamBlockers(TEAM, null, OTHER);

        assertThat(responses).hasSize(1);
        assertThat(responses.get(0).ageDays()).isEqualTo(2);
    }

    @Test
    void listWithBadStatusIsBadRequest() {
        teamWithOwner(OWNER);
        member(OTHER);

        assertThatThrownBy(() -> service.getTeamBlockers(TEAM, "CLOSED", OTHER))
                .isInstanceOf(BadRequestException.class)
                .hasMessage("Status must be OPEN or RESOLVED");

        verifyNoInteractions(blockerRepository);
    }

    @Test
    void listOpenCallsFindAllByIdOnceAndMapsNames() {
        LocalDate today = LocalDate.now(CLOCK);
        teamWithOwner(OWNER);
        member(OTHER);
        Blocker recent = blocker(50L, BlockerStatus.OPEN, "Waiting on API keys", 11L, today.plusDays(1));
        Blocker older = blocker(51L, BlockerStatus.OPEN, "No access to staging", OTHER, today.minusDays(3));
        when(blockerRepository.findByTeamIdAndStatusOrderByReportedOnAscIdAsc(TEAM, BlockerStatus.OPEN))
                .thenReturn(List.of(older, recent));
        when(userRepository.findAllById(any())).thenReturn(List.of(user(OTHER, "Sam")));

        List<BlockerResponse> responses = service.getTeamBlockers(TEAM, null, OTHER);

        assertThat(responses).hasSize(2);
        BlockerResponse first = responses.get(0);
        assertThat(first.reportedByName()).isEqualTo("Sam");
        assertThat(first.ageDays()).isEqualTo(3);
        assertThat(first.status()).isEqualTo("OPEN");
        assertThat(first.text()).isEqualTo("No access to staging");
        BlockerResponse second = responses.get(1);
        assertThat(second.reportedByName()).isEqualTo("Former member");
        assertThat(second.ageDays()).isZero();
        verify(userRepository, times(1)).findAllById(any());
    }

    @Test
    void listResolvedUsesLastThirtyDays() {
        teamWithOwner(OWNER);
        member(OTHER);
        LocalDateTime resolvedAt = LocalDateTime.now(CLOCK).minusDays(1);
        Blocker blocker = blocker(50L, BlockerStatus.RESOLVED, "Waiting on API keys", REPORTER, LocalDate.now(CLOCK).minusDays(4));
        blocker.setResolvedAt(resolvedAt);
        blocker.setResolvedByUserId(OWNER);
        stubResolvedList(blocker);

        List<BlockerResponse> responses = service.getTeamBlockers(TEAM, " resolved ", OTHER);

        assertThat(responses).hasSize(1);
        assertThat(responses.get(0).status()).isEqualTo("RESOLVED");
        assertThat(responses.get(0).resolvedByName()).isEqualTo("Olga");
        ArgumentCaptor<LocalDateTime> cutoffCaptor = ArgumentCaptor.forClass(LocalDateTime.class);
        verify(blockerRepository).findTop100ByTeamIdAndStatusAndResolvedAtAfterOrderByResolvedAtDesc(
                eq(TEAM), eq(BlockerStatus.RESOLVED), cutoffCaptor.capture());
        assertThat(cutoffCaptor.getValue()).isAfter(LocalDateTime.now(CLOCK).minusDays(30).minusSeconds(5))
                .isBefore(LocalDateTime.now(CLOCK).minusDays(30).plusSeconds(5));
    }

    private void stubResolvedList(Blocker blocker) {
        when(blockerRepository.findTop100ByTeamIdAndStatusAndResolvedAtAfterOrderByResolvedAtDesc(
                anyLong(), eq(BlockerStatus.RESOLVED), any(LocalDateTime.class))).thenReturn(List.of(blocker));
        when(userRepository.findAllById(any())).thenReturn(List.of(user(REPORTER, "Sam"), user(OWNER, "Olga")));
    }

    @Test
    void listOnDeletedTeamIsNotFound() {
        Team team = teamWithOwner(OWNER);
        team.setDeleted(true);

        assertThatThrownBy(() -> service.getTeamBlockers(TEAM, null, REPORTER))
                .isInstanceOf(ResourceNotFoundException.class)
                .hasMessage("Team has been deleted");

        verifyNoInteractions(blockerRepository);
    }

    private Team teamWithOwner(long ownerId) {
        Team team = new Team();
        team.setId(TEAM);
        team.setName("Core");
        team.setOwnerUserId(ownerId);
        team.setDeleted(false);
        when(teamRepository.findById(TEAM)).thenReturn(Optional.of(team));
        return team;
    }

    private void member(long userId) {
        when(teamService.isTeamMember(userId, TEAM)).thenReturn(true);
    }

    private Standup standup(long id, long userId, String blockersText, LocalDate date) {
        Standup standup = new Standup();
        standup.setId(id);
        standup.setTeamId(TEAM);
        standup.setUserId(userId);
        standup.setDate(date);
        standup.setBlockersText(blockersText);
        return standup;
    }

    private Blocker blocker(long id, BlockerStatus status, String text, long reporterId, LocalDate reportedOn) {
        Blocker blocker = new Blocker();
        blocker.setId(id);
        blocker.setTeamId(TEAM);
        blocker.setReportedByUserId(reporterId);
        blocker.setReportedOn(reportedOn);
        blocker.setText(text);
        blocker.setStatus(status);
        return blocker;
    }

    private User user(long id, String name) {
        User user = new User();
        user.setId(id);
        user.setName(name);
        user.setEmail("user" + id + "@example.com");
        return user;
    }
}
