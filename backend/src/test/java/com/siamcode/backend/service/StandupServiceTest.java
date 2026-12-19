package com.siamcode.backend.service;

import com.siamcode.backend.dto.request.CreateStandupRequest;
import com.siamcode.backend.entity.Blocker;
import com.siamcode.backend.entity.BlockerStatus;
import com.siamcode.backend.entity.Standup;
import com.siamcode.backend.entity.Team;
import com.siamcode.backend.entity.User;
import com.siamcode.backend.exception.BadRequestException;
import com.siamcode.backend.repository.StandupRepository;
import com.siamcode.backend.repository.TeamRepository;
import com.siamcode.backend.repository.UserRepository;
import com.siamcode.backend.util.EntityMapper;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.mockito.InOrder;

import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.inOrder;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

class StandupServiceTest {

    private static final long TEAM = 5L;
    private static final long REPORTER = 9L;
    private static final long OWNER = 1L;
    private static final Clock CLOCK = Clock.fixed(Instant.parse("2026-12-19T18:30:00Z"),
            ZoneId.of("Asia/Dhaka"));
    private static final LocalDate TODAY = LocalDate.of(2026, 12, 20);

    private final StandupRepository standupRepository = mock(StandupRepository.class);
    private final UserRepository userRepository = mock(UserRepository.class);
    private final TeamService teamService = mock(TeamService.class);
    private final TeamRepository teamRepository = mock(TeamRepository.class);
    private final EmailService emailService = mock(EmailService.class);
    private final BlockerService blockerService = mock(BlockerService.class);
    private final StandupService service = new StandupService(standupRepository, userRepository, teamService,
            teamRepository, emailService, new EntityMapper(), blockerService, CLOCK);

    @Test
    void createWithNewBlockerSendsAlertToOwnerOnce() {
        prepareCreate();
        teamWithOwner(OWNER);
        when(userRepository.findById(REPORTER)).thenReturn(Optional.of(user(REPORTER, "Sam", "sam@example.com")));
        when(userRepository.findById(OWNER)).thenReturn(Optional.of(user(OWNER, "Olga", "owner@example.com")));
        when(blockerService.syncFromStandup(any(Standup.class))).thenReturn(Optional.of(blocker()));

        service.createStandup(TEAM, REPORTER,
                new CreateStandupRequest("Yesterday", "Today", "Waiting on API keys"));

        verify(emailService, times(1)).sendBlockerAlert("owner@example.com", "Sam", "Core", "Waiting on API keys",
                TEAM);
    }

    @Test
    void createWithoutNewBlockerSendsNoAlert() {
        prepareCreate();
        when(userRepository.findById(REPORTER)).thenReturn(Optional.of(user(REPORTER, "Sam", "sam@example.com")));
        when(blockerService.syncFromStandup(any(Standup.class))).thenReturn(Optional.empty());

        service.createStandup(TEAM, REPORTER, new CreateStandupRequest("Yesterday", "Today", "None"));

        verifyNoInteractions(emailService);
    }

    @Test
    void ownerReportingOwnBlockerSendsNoAlert() {
        prepareCreate();
        teamWithOwner(REPORTER);
        when(userRepository.findById(REPORTER)).thenReturn(Optional.of(user(REPORTER, "Sam", "sam@example.com")));
        when(blockerService.syncFromStandup(any(Standup.class))).thenReturn(Optional.of(blocker()));

        service.createStandup(TEAM, REPORTER,
                new CreateStandupRequest("Yesterday", "Today", "Waiting on API keys"));

        verify(emailService, never()).sendBlockerAlert(anyString(), anyString(), anyString(), anyString(), anyLong());
    }

    @Test
    void updateWithEmptySyncSendsNoAlert() {
        Standup standup = new Standup();
        standup.setId(100L);
        standup.setTeamId(TEAM);
        standup.setUserId(REPORTER);
        standup.setDate(TODAY);
        standup.setBlockersText("Waiting on API keys");
        when(standupRepository.findById(100L)).thenReturn(Optional.of(standup));
        when(standupRepository.save(any(Standup.class))).thenAnswer(invocation -> invocation.getArgument(0));
        when(userRepository.findById(REPORTER)).thenReturn(Optional.of(user(REPORTER, "Sam", "sam@example.com")));
        when(blockerService.syncFromStandup(any(Standup.class))).thenReturn(Optional.empty());

        service.updateStandup(100L, REPORTER,
                new CreateStandupRequest("Yesterday", "Today", "Waiting on API keys"));

        verifyNoInteractions(emailService);
    }

    @Test
    void updateWithNewBlockerSendsAlert() {
        Standup standup = new Standup();
        standup.setId(100L);
        standup.setTeamId(TEAM);
        standup.setUserId(REPORTER);
        standup.setDate(TODAY);
        when(standupRepository.findById(100L)).thenReturn(Optional.of(standup));
        when(standupRepository.save(any(Standup.class))).thenAnswer(invocation -> invocation.getArgument(0));
        when(userRepository.findById(REPORTER)).thenReturn(Optional.of(user(REPORTER, "Sam", "sam@example.com")));
        teamWithOwner(OWNER);
        when(userRepository.findById(OWNER)).thenReturn(Optional.of(user(OWNER, "Olga", "owner@example.com")));
        when(blockerService.syncFromStandup(any(Standup.class))).thenReturn(Optional.of(blocker()));

        service.updateStandup(100L, REPORTER,
                new CreateStandupRequest("Yesterday", "Today", "Waiting on API keys"));

        verify(emailService).sendBlockerAlert("owner@example.com", "Sam", "Core", "Waiting on API keys", TEAM);
    }

    @Test
    void createStillSucceedsWhenAlertFails() {
        prepareCreate();
        teamWithOwner(OWNER);
        when(userRepository.findById(REPORTER)).thenReturn(Optional.of(user(REPORTER, "Sam", "sam@example.com")));
        when(userRepository.findById(OWNER)).thenReturn(Optional.of(user(OWNER, "Olga", "owner@example.com")));
        when(blockerService.syncFromStandup(any(Standup.class))).thenReturn(Optional.of(blocker()));
        doThrow(new RuntimeException("Brevo down")).when(emailService)
                .sendBlockerAlert(anyString(), anyString(), anyString(), anyString(), anyLong());

        service.createStandup(TEAM, REPORTER,
                new CreateStandupRequest("Yesterday", "Today", "Waiting on API keys"));

        verify(emailService).sendBlockerAlert(eq("owner@example.com"), eq("Sam"), eq("Core"),
                eq("Waiting on API keys"), eq(TEAM));
    }

    @Test
    void deleteRemovesBlockerBeforeDeletingStandup() {
        Standup standup = new Standup();
        standup.setId(100L);
        standup.setUserId(REPORTER);
        when(standupRepository.findById(100L)).thenReturn(Optional.of(standup));

        service.deleteStandup(100L, REPORTER);

        InOrder order = inOrder(blockerService, standupRepository);
        order.verify(blockerService).removeForStandup(100L);
        order.verify(standupRepository).delete(standup);
    }

    @Test
    void createUsesAppZoneDateAfterMidnightInDhaka() {
        prepareCreate();
        when(userRepository.findById(REPORTER)).thenReturn(Optional.of(user(REPORTER, "Sam", "sam@example.com")));
        when(blockerService.syncFromStandup(any(Standup.class))).thenReturn(Optional.empty());

        service.createStandup(TEAM, REPORTER, new CreateStandupRequest("Yesterday", "Today", "None"));

        verify(standupRepository).findByTeamIdAndUserIdAndDate(TEAM, REPORTER, TODAY);
        ArgumentCaptor<Standup> saved = ArgumentCaptor.forClass(Standup.class);
        verify(standupRepository).save(saved.capture());
        assertThat(saved.getValue().getDate()).isEqualTo(TODAY);
    }

    @Test
    void updateAllowedForTodayInAppZone() {
        Standup standup = new Standup();
        standup.setId(100L);
        standup.setTeamId(TEAM);
        standup.setUserId(REPORTER);
        standup.setDate(TODAY);
        when(standupRepository.findById(100L)).thenReturn(Optional.of(standup));
        when(standupRepository.save(any(Standup.class))).thenAnswer(invocation -> invocation.getArgument(0));
        when(userRepository.findById(REPORTER)).thenReturn(Optional.of(user(REPORTER, "Sam", "sam@example.com")));
        when(blockerService.syncFromStandup(any(Standup.class))).thenReturn(Optional.empty());

        service.updateStandup(100L, REPORTER,
                new CreateStandupRequest("Yesterday", "Today", "Waiting on API keys"));

        verify(standupRepository).save(standup);
    }

    @Test
    void updateRefusedForPreviousDayInAppZone() {
        Standup standup = new Standup();
        standup.setId(100L);
        standup.setTeamId(TEAM);
        standup.setUserId(REPORTER);
        standup.setDate(TODAY.minusDays(1));
        when(standupRepository.findById(100L)).thenReturn(Optional.of(standup));

        assertThatThrownBy(() -> service.updateStandup(100L, REPORTER,
                new CreateStandupRequest("Yesterday", "Today", "Waiting on API keys")))
                .isInstanceOf(BadRequestException.class)
                .hasMessage("Can only update today's standup");

        verify(standupRepository, never()).save(any(Standup.class));
    }

    private void prepareCreate() {
        when(teamService.isTeamMember(REPORTER, TEAM)).thenReturn(true);
        when(standupRepository.findByTeamIdAndUserIdAndDate(eq(TEAM), eq(REPORTER), any(LocalDate.class)))
                .thenReturn(Optional.empty());
        when(standupRepository.save(any(Standup.class))).thenAnswer(invocation -> {
            Standup saved = invocation.getArgument(0);
            saved.setId(100L);
            return saved;
        });
    }

    private void teamWithOwner(long ownerId) {
        Team team = new Team();
        team.setId(TEAM);
        team.setName("Core");
        team.setOwnerUserId(ownerId);
        team.setDeleted(false);
        when(teamRepository.findById(TEAM)).thenReturn(Optional.of(team));
    }

    private Blocker blocker() {
        Blocker blocker = new Blocker();
        blocker.setId(50L);
        blocker.setTeamId(TEAM);
        blocker.setReportedByUserId(REPORTER);
        blocker.setText("Waiting on API keys");
        blocker.setStatus(BlockerStatus.OPEN);
        return blocker;
    }

    private User user(long id, String name, String email) {
        User user = new User();
        user.setId(id);
        user.setName(name);
        user.setEmail(email);
        return user;
    }
}
