package com.siamcode.backend.service;

import com.siamcode.backend.dto.response.TeamResponse;
import com.siamcode.backend.entity.InvitationStatus;
import com.siamcode.backend.entity.Team;
import com.siamcode.backend.entity.TeamMember;
import com.siamcode.backend.exception.ForbiddenException;
import com.siamcode.backend.exception.ResourceNotFoundException;
import com.siamcode.backend.repository.TeamMemberRepository;
import com.siamcode.backend.repository.TeamRepository;
import com.siamcode.backend.repository.UserRepository;
import com.siamcode.backend.util.EntityMapper;
import org.junit.jupiter.api.Test;

import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

class TeamServiceTest {

    private static final long TEAM = 5L;
    private static final long MEMBER = 9L;

    private final TeamRepository teamRepository = mock(TeamRepository.class);
    private final TeamMemberRepository teamMemberRepository = mock(TeamMemberRepository.class);
    private final UserRepository userRepository = mock(UserRepository.class);
    private final EmailService emailService = mock(EmailService.class);
    private final TeamService service = new TeamService(teamRepository, teamMemberRepository, userRepository,
            emailService, new EntityMapper());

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
}
