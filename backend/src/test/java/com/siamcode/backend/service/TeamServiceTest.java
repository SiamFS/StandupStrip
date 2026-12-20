package com.siamcode.backend.service;

import com.siamcode.backend.dto.request.UpdateTeamRequest;
import com.siamcode.backend.dto.response.TeamResponse;
import com.siamcode.backend.entity.InvitationStatus;
import com.siamcode.backend.entity.Team;
import com.siamcode.backend.entity.TeamMember;
import com.siamcode.backend.entity.User;
import com.siamcode.backend.exception.BadRequestException;
import com.siamcode.backend.exception.ForbiddenException;
import com.siamcode.backend.exception.ResourceNotFoundException;
import com.siamcode.backend.repository.TeamMemberRepository;
import com.siamcode.backend.repository.TeamRepository;
import com.siamcode.backend.repository.UserRepository;
import com.siamcode.backend.service.demo.DemoGuard;
import com.siamcode.backend.util.EntityMapper;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;

import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

class TeamServiceTest {

    private static final long TEAM = 5L;
    private static final long MEMBER = 9L;
    private static final long DEMO = 12L;

    private final TeamRepository teamRepository = mock(TeamRepository.class);
    private final TeamMemberRepository teamMemberRepository = mock(TeamMemberRepository.class);
    private final UserRepository userRepository = mock(UserRepository.class);
    private final EmailService emailService = mock(EmailService.class);
    private final TeamService service = new TeamService(teamRepository, teamMemberRepository, userRepository,
            emailService, new EntityMapper(), new DemoGuard(userRepository));

    @Test
    void demoUserCannotCreateTeam() {
        User demoUser = new User();
        demoUser.setId(DEMO);
        demoUser.setDemo(true);
        when(userRepository.findById(DEMO)).thenReturn(Optional.of(demoUser));

        assertThatThrownBy(() -> service.createTeam(new com.siamcode.backend.dto.request.CreateTeamRequest("New", null),
                DEMO))
                .isInstanceOf(ForbiddenException.class)
                .hasMessage("This isn't available in the demo");

        verify(teamRepository, never()).save(any());
    }

    @Test
    void demoOwnerCannotAddMember() {
        User demoUser = new User();
        demoUser.setId(DEMO);
        demoUser.setDemo(true);
        when(userRepository.findById(DEMO)).thenReturn(Optional.of(demoUser));

        assertThatThrownBy(() -> service.addMember(TEAM,
                new com.siamcode.backend.dto.request.AddTeamMemberRequest("sam@example.com", "MEMBER"), DEMO))
                .isInstanceOf(ForbiddenException.class)
                .hasMessage("This isn't available in the demo");

        verify(teamMemberRepository, never()).save(any());
    }

    @Test
    void realUserCannotJoinDemoTeam() {
        User realUser = new User();
        realUser.setId(MEMBER);
        User demoOwner = new User();
        demoOwner.setId(DEMO);
        demoOwner.setDemo(true);
        when(userRepository.findById(MEMBER)).thenReturn(Optional.of(realUser));
        when(userRepository.findById(DEMO)).thenReturn(Optional.of(demoOwner));

        Team team = new Team();
        team.setId(TEAM);
        team.setOwnerUserId(DEMO);
        when(teamRepository.findByInviteCodeAndDeletedFalse("CODE")).thenReturn(Optional.of(team));

        assertThatThrownBy(() -> service.joinTeamByCode("CODE", MEMBER))
                .isInstanceOf(ForbiddenException.class)
                .hasMessage("This isn't available in the demo");

        verify(teamMemberRepository, never()).save(any());
    }

    @Test
    void getTeamByIdRejectsNonMember() {
        Team team = new Team();
        team.setId(TEAM);
        team.setName("Core");
        when(teamRepository.findById(TEAM)).thenReturn(Optional.of(team));
        when(teamMemberRepository.findByTeamIdAndUserId(TEAM, MEMBER)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> service.getTeamById(TEAM, MEMBER))
                .isInstanceOf(ForbiddenException.class)
                .hasMessage("You are not a member of this team");
    }

    @Test
    void getTeamByIdReturnsTeamForMember() {
        Team team = new Team();
        team.setId(TEAM);
        team.setName("Core");
        when(teamRepository.findById(TEAM)).thenReturn(Optional.of(team));
        TeamMember member = new TeamMember();
        member.setTeamId(TEAM);
        member.setUserId(MEMBER);
        member.setStatus(InvitationStatus.ACCEPTED);
        when(teamMemberRepository.findByTeamIdAndUserId(TEAM, MEMBER)).thenReturn(Optional.of(member));

        TeamResponse response = service.getTeamById(TEAM, MEMBER);

        assertThat(response.getId()).isEqualTo(TEAM);
        assertThat(response.getName()).isEqualTo("Core");
    }

    @Test
    void getTeamMembersRejectsNonMember() {
        when(teamMemberRepository.findByTeamIdAndUserId(TEAM, MEMBER)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> service.getTeamMembers(TEAM, MEMBER))
                .isInstanceOf(ForbiddenException.class)
                .hasMessage("You are not a member of this team");

        verifyNoInteractions(userRepository);
    }

    @Test
    void getTeamByIdStillReportsDeletedTeam() {
        Team team = new Team();
        team.setId(TEAM);
        team.setDeleted(true);
        when(teamRepository.findById(TEAM)).thenReturn(Optional.of(team));

        assertThatThrownBy(() -> service.getTeamById(TEAM, MEMBER))
                .isInstanceOf(ResourceNotFoundException.class)
                .hasMessage("Team has been deleted");

        verifyNoInteractions(teamMemberRepository);
    }

    @Test
    void joinTeamByCodeReusesRejectedRow() {
        Team team = new Team();
        team.setId(TEAM);
        when(teamRepository.findByInviteCodeAndDeletedFalse("CODE")).thenReturn(Optional.of(team));

        TeamMember existing = new TeamMember();
        existing.setId(77L);
        existing.setTeamId(TEAM);
        existing.setUserId(MEMBER);
        existing.setRole("MEMBER");
        existing.setStatus(InvitationStatus.REJECTED);
        when(teamMemberRepository.findByTeamIdAndUserId(TEAM, MEMBER)).thenReturn(Optional.of(existing));

        service.joinTeamByCode("CODE", MEMBER);

        ArgumentCaptor<TeamMember> captor = ArgumentCaptor.forClass(TeamMember.class);
        verify(teamMemberRepository).save(captor.capture());
        TeamMember saved = captor.getValue();
        assertThat(saved.getId()).isEqualTo(77L);
        assertThat(saved.getStatus()).isEqualTo(InvitationStatus.ACCEPTED);
        assertThat(saved.getRespondedAt()).isNotNull();
    }

    @Test
    void joinTeamByCodeRejectsAcceptedMember() {
        Team team = new Team();
        team.setId(TEAM);
        when(teamRepository.findByInviteCodeAndDeletedFalse("CODE")).thenReturn(Optional.of(team));

        TeamMember existing = new TeamMember();
        existing.setId(77L);
        existing.setTeamId(TEAM);
        existing.setUserId(MEMBER);
        existing.setStatus(InvitationStatus.ACCEPTED);
        when(teamMemberRepository.findByTeamIdAndUserId(TEAM, MEMBER)).thenReturn(Optional.of(existing));

        assertThatThrownBy(() -> service.joinTeamByCode("CODE", MEMBER))
                .isInstanceOf(BadRequestException.class)
                .hasMessage("You are already a member of this team");

        verify(teamMemberRepository, never()).save(any());
    }

    @Test
    void joinTeamByCodeCreatesRowForNewUser() {
        Team team = new Team();
        team.setId(TEAM);
        when(teamRepository.findByInviteCodeAndDeletedFalse("CODE")).thenReturn(Optional.of(team));
        when(teamMemberRepository.findByTeamIdAndUserId(TEAM, MEMBER)).thenReturn(Optional.empty());

        service.joinTeamByCode("CODE", MEMBER);

        ArgumentCaptor<TeamMember> captor = ArgumentCaptor.forClass(TeamMember.class);
        verify(teamMemberRepository).save(captor.capture());
        TeamMember saved = captor.getValue();
        assertThat(saved.getId()).isNull();
        assertThat(saved.getStatus()).isEqualTo(InvitationStatus.ACCEPTED);
        assertThat(saved.getRole()).isEqualTo("MEMBER");
    }

    private Team ownedTeam() {
        Team team = new Team();
        team.setId(TEAM);
        team.setName("Core");
        team.setDescription("Platform squad");
        team.setOwnerUserId(MEMBER);
        when(teamRepository.findById(TEAM)).thenReturn(Optional.of(team));
        when(teamRepository.save(any(Team.class))).thenAnswer(invocation -> invocation.getArgument(0));
        return team;
    }

    @Test
    void updateTeamRenameKeepsDescription() {
        Team team = ownedTeam();

        TeamResponse response = service.updateTeam(TEAM, new UpdateTeamRequest("  Core Platform ", null), MEMBER);

        assertThat(team.getName()).isEqualTo("Core Platform");
        assertThat(team.getDescription()).isEqualTo("Platform squad");
        assertThat(response.getName()).isEqualTo("Core Platform");
    }

    @Test
    void updateTeamDescriptionOnlyKeepsName() {
        Team team = ownedTeam();

        service.updateTeam(TEAM, new UpdateTeamRequest(null, "Payments squad"), MEMBER);

        assertThat(team.getName()).isEqualTo("Core");
        assertThat(team.getDescription()).isEqualTo("Payments squad");
    }

    @Test
    void updateTeamEmptyDescriptionClearsIt() {
        Team team = ownedTeam();

        service.updateTeam(TEAM, new UpdateTeamRequest(null, "   "), MEMBER);

        assertThat(team.getDescription()).isNull();
    }

    @Test
    void updateTeamRejectsBlankName() {
        ownedTeam();

        assertThatThrownBy(() -> service.updateTeam(TEAM, new UpdateTeamRequest("   ", null), MEMBER))
                .isInstanceOf(BadRequestException.class)
                .hasMessage("Team name is required");
        verify(teamRepository, never()).save(any());
    }

    @Test
    void updateTeamRejectsNonOwner() {
        ownedTeam();

        assertThatThrownBy(() -> service.updateTeam(TEAM, new UpdateTeamRequest("New", null), 99L))
                .isInstanceOf(ForbiddenException.class);
        verify(teamRepository, never()).save(any());
    }
}
