package com.siamcode.backend.service.demo;

import org.springframework.security.crypto.password.PasswordEncoder;
import com.siamcode.backend.entity.BlockerStatus;
import com.siamcode.backend.entity.InvitationStatus;
import com.siamcode.backend.entity.Standup;
import com.siamcode.backend.entity.Team;
import com.siamcode.backend.entity.TeamMember;
import com.siamcode.backend.entity.User;
import com.siamcode.backend.repository.BlockerRepository;
import com.siamcode.backend.repository.StandupRepository;
import com.siamcode.backend.repository.TeamMemberRepository;
import com.siamcode.backend.repository.TeamRepository;
import com.siamcode.backend.repository.UserRepository;
import com.siamcode.backend.support.TestcontainersConfiguration;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;

import java.time.Clock;
import java.time.LocalDate;
import java.util.Comparator;
import java.util.List;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;

@SpringBootTest
@Import(TestcontainersConfiguration.class)
class DemoDataServiceTest {

    @Autowired
    private PasswordEncoder passwordEncoder;

    @Autowired
    private DemoDataService demoDataService;

    @Autowired
    private UserRepository userRepository;

    @Autowired
    private TeamRepository teamRepository;

    @Autowired
    private TeamMemberRepository teamMemberRepository;

    @Autowired
    private StandupRepository standupRepository;

    @Autowired
    private BlockerRepository blockerRepository;

    @Autowired
    private Clock clock;

    @Test
    void resetCreatesDemoTeam() {
        demoDataService.reset();
        LocalDate today = LocalDate.now(clock);
        Team team = demoTeam();

        assertThat(demoUsers()).hasSize(5);
        assertThat(team.getName()).isEqualTo(DemoAccounts.TEAM_NAME);

        List<TeamMember> members = teamMemberRepository.findByTeamId(team.getId());
        assertThat(members).hasSize(5);
        assertThat(members).allMatch(member -> member.getStatus() == InvitationStatus.ACCEPTED);

        assertThat(standupRepository.findByTeamIdAndDate(team.getId(), today)).hasSize(3);
        assertThat(blockerRepository.findByTeamIdAndStatus(team.getId(), BlockerStatus.OPEN)).hasSize(5);
        assertThat(blockerRepository.findByTeamIdAndStatus(team.getId(), BlockerStatus.RESOLVED)).hasSize(3);
    }

    @Test
    void demoUsersSignInWithTheSharedPassword() {
        demoDataService.reset();
        User owner = demoUsers().stream()
                .filter(user -> user.getEmail().equals(DemoAccounts.OWNER.email())).findFirst().orElseThrow();
        owner.setPasswordHash(passwordEncoder.encode("an-old-random-password"));
        userRepository.save(owner);

        demoDataService.reset();

        assertThat(demoUsers()).allMatch(user -> passwordEncoder.matches(DemoAccounts.PASSWORD, user.getPasswordHash()));
    }

    @Test
    void resetIsRepeatable() {
        demoDataService.reset();
        Team firstTeam = demoTeam();
        List<Long> firstUserIds = demoUsers().stream().map(User::getId).sorted(Comparator.naturalOrder()).toList();

        demoDataService.reset();
        Team secondTeam = demoTeam();
        List<Long> secondUserIds = demoUsers().stream().map(User::getId).sorted(Comparator.naturalOrder()).toList();

        assertThat(secondTeam.getId()).isEqualTo(firstTeam.getId());
        assertThat(secondUserIds).isEqualTo(firstUserIds);
        assertThat(teamMemberRepository.findByTeamId(secondTeam.getId())).hasSize(5);
        assertThat(blockerRepository.findByTeamIdAndStatus(secondTeam.getId(), BlockerStatus.OPEN)).hasSize(5);
        assertThat(blockerRepository.findByTeamIdAndStatus(secondTeam.getId(), BlockerStatus.RESOLVED)).hasSize(3);
    }

    @Test
    void resetLeavesOtherTeamsAlone() {
        LocalDate today = LocalDate.now(clock);

        User realUser = new User();
        realUser.setName("Real Owner");
        realUser.setEmail("real." + UUID.randomUUID() + "@company.io");
        realUser.setPasswordHash("hash");
        realUser.setVerified(true);
        realUser = userRepository.save(realUser);

        Team realTeam = new Team();
        realTeam.setName("Real Team " + UUID.randomUUID());
        realTeam.setOwnerUserId(realUser.getId());
        realTeam.setDeleted(false);
        realTeam = teamRepository.save(realTeam);

        Standup standup = new Standup();
        standup.setTeamId(realTeam.getId());
        standup.setUserId(realUser.getId());
        standup.setDate(today);
        standup.setYesterdayText("Shipped the invoice export");
        standup.setTodayText("Reviewing the billing dashboard");
        standup.setBlockersText("None");
        standup = standupRepository.save(standup);
        Long standupId = standup.getId();

        demoDataService.reset();

        assertThat(standupRepository.findById(standupId)).isPresent();
    }

    private List<User> demoUsers() {
        return userRepository.findAll().stream().filter(User::isDemo).toList();
    }

    private Team demoTeam() {
        User owner = userRepository.findByEmailIgnoreCase(DemoAccounts.OWNER.email()).orElseThrow();
        return teamRepository.findFirstByOwnerUserIdAndNameAndDeletedFalse(owner.getId(), DemoAccounts.TEAM_NAME)
                .orElseThrow();
    }
}
