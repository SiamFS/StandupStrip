package com.siamcode.backend.service.demo;

import com.siamcode.backend.entity.Blocker;
import com.siamcode.backend.entity.BlockerStatus;
import com.siamcode.backend.entity.InvitationStatus;
import com.siamcode.backend.entity.Standup;
import com.siamcode.backend.entity.Team;
import com.siamcode.backend.entity.TeamMember;
import com.siamcode.backend.entity.User;
import com.siamcode.backend.repository.BlockerRepository;
import com.siamcode.backend.repository.BlockerThemeReportRepository;
import com.siamcode.backend.repository.StandupRepository;
import com.siamcode.backend.repository.StandupSummaryRepository;
import com.siamcode.backend.repository.TeamMemberRepository;
import com.siamcode.backend.repository.TeamRepository;
import com.siamcode.backend.repository.UserRepository;
import com.siamcode.backend.repository.WeeklySummaryRepository;
import com.siamcode.backend.service.BlockerService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;

/** Seeds and resets the demo team. Only rows whose team id is the demo team's are deleted. */
@Service
@Slf4j
@RequiredArgsConstructor
public class DemoDataService {

    private static final Map<String, List<String>> WORK_ITEMS = Map.of(
            "maya", List.of(
                    "Reviewed the billing dashboard roadmap and cut the next sprint scope",
                    "Ran the weekly stakeholder sync and captured the billing priorities",
                    "Reviewed the invoice export pull request and left feedback",
                    "Planned the billing dashboard milestones for the next two weeks",
                    "Met with support to review the top billing questions from customers",
                    "Reviewed the design handoff for the invoice settings page",
                    "Wrote the planning notes for the billing dashboard release"),
            "arif", List.of(
                    "Built the invoice line item endpoint for the billing API",
                    "Fixed rounding in the invoice total calculation",
                    "Added retry handling for billing webhook deliveries",
                    "Wrote tests for the invoice status transition endpoint",
                    "Moved the billing API to the shared pagination helper",
                    "Debugged duplicate webhook events in the billing service",
                    "Documented the invoice API request and response shapes"),
            "priya", List.of(
                    "Built the invoice list page with filters and empty states",
                    "Wired the invoice detail page to the billing API",
                    "Fixed layout issues on the invoice settings form",
                    "Added loading and error states to the invoice pages",
                    "Reviewed the invoice settings copy with the design team",
                    "Made the invoice table sortable by date and amount",
                    "Fixed keyboard focus order on the invoice settings page"),
            "daniel", List.of(
                    "Wrote the test plan for invoice creation and editing",
                    "Ran the regression suite against the billing dashboard",
                    "Filed bugs for the invoice total mismatch on the staging build",
                    "Checked the invoice settings flow on small screens",
                    "Updated the regression checklist for the billing release",
                    "Reproduced the invoice export failure and added steps to the ticket",
                    "Verified the billing fixes from the last release on staging"),
            "sofia", List.of(
                    "Moved the billing build to the new CI pipeline",
                    "Added alerts for billing API error rates",
                    "Refreshed the staging environment with the latest billing build",
                    "Cut the build time by caching dependencies in CI",
                    "Set up log retention for the staging services",
                    "Reviewed the deployment checklist for the billing release",
                    "Fixed the flaky deploy step for the staging environment"));

    private static final Map<String, Map<Integer, String>> BLOCKERS = Map.of(
            "arif", Map.of(
                    10, "Payment sandbox keys are missing from the shared vault",
                    2, "Integration tests for the billing service time out in CI",
                    0, "Integration tests for the billing service time out in CI"),
            "priya", Map.of(
                    8, "Blocked on the API contract for invoice line items",
                    0, "Waiting on final designs for the invoice settings page"),
            "daniel", Map.of(
                    5, "Test data for multi-currency invoices is not seeded on staging",
                    1, "Staging database credentials expired and ops has not rotated them yet"),
            "sofia", Map.of(
                    2, "CI runners are out of disk space, so builds queue for 20 minutes"));

    private static final Map<String, String> RESOLUTION_NOTES = Map.of(
            "Payment sandbox keys are missing from the shared vault", "Added the sandbox keys to the vault",
            "Blocked on the API contract for invoice line items", "Agreed the contract in Tuesday's sync",
            "Test data for multi-currency invoices is not seeded on staging", "Seed script merged");

    private final UserRepository userRepository;
    private final TeamRepository teamRepository;
    private final TeamMemberRepository teamMemberRepository;
    private final StandupRepository standupRepository;
    private final StandupSummaryRepository standupSummaryRepository;
    private final WeeklySummaryRepository weeklySummaryRepository;
    private final BlockerRepository blockerRepository;
    private final BlockerThemeReportRepository blockerThemeReportRepository;
    private final BlockerService blockerService;
    private final PasswordEncoder passwordEncoder;
    private final Clock clock;

    @Transactional
    public void reset() {
        LocalDate today = LocalDate.now(clock);

        User owner = ensureDemoUser(DemoAccounts.OWNER);
        List<User> members = DemoAccounts.MEMBERS.stream().map(this::ensureDemoUser).toList();

        Team team = teamRepository
                .findFirstByOwnerUserIdAndNameAndDeletedFalse(owner.getId(), DemoAccounts.TEAM_NAME)
                .orElseGet(() -> createTeam(owner));

        ensureMembership(team, owner, members);
        deleteTeamData(team.getId());

        Map<DemoAccounts.Person, User> people = new LinkedHashMap<>();
        people.put(DemoAccounts.OWNER, owner);
        for (int index = 0; index < DemoAccounts.MEMBERS.size(); index++) {
            people.put(DemoAccounts.MEMBERS.get(index), members.get(index));
        }

        int standupCount = seedStandups(team, people, today);
        resolveOldBlockers(team, owner, today);
        int openCount = blockerRepository.findByTeamIdAndStatus(team.getId(), BlockerStatus.OPEN).size();

        log.info("Demo team {} reset: {} standups, {} open blockers", team.getName(), standupCount, openCount);
    }

    private User ensureDemoUser(DemoAccounts.Person person) {
        Optional<User> existing = userRepository.findByEmailIgnoreCase(person.email());
        if (existing.isPresent()) {
            User user = existing.get();
            if (!user.isDemo()) {
                throw new IllegalStateException(
                        "Demo email " + person.email() + " belongs to a real account; demo data not seeded");
            }
            if (!passwordEncoder.matches(DemoAccounts.PASSWORD, user.getPasswordHash())) {
                user.setPasswordHash(passwordEncoder.encode(DemoAccounts.PASSWORD));
                return userRepository.save(user);
            }
            return user;
        }

        User user = new User();
        user.setName(person.name());
        user.setEmail(person.email());
        user.setDemo(true);
        user.setVerified(true);
        user.setPasswordHash(passwordEncoder.encode(DemoAccounts.PASSWORD));
        return userRepository.save(user);
    }

    private Team createTeam(User owner) {
        Team team = new Team();
        team.setName(DemoAccounts.TEAM_NAME);
        team.setDescription(DemoAccounts.TEAM_DESCRIPTION);
        team.setOwnerUserId(owner.getId());
        team.setDeleted(false);
        return teamRepository.save(team);
    }

    private void ensureMembership(Team team, User owner, List<User> members) {
        Set<Long> keptUserIds = new HashSet<>();
        keptUserIds.add(owner.getId());
        members.forEach(member -> keptUserIds.add(member.getId()));

        for (TeamMember existing : teamMemberRepository.findByTeamId(team.getId())) {
            if (!keptUserIds.contains(existing.getUserId())) {
                teamMemberRepository.delete(existing);
            }
        }

        LocalDateTime now = LocalDateTime.now(clock);
        ensureMember(team, owner, "OWNER", now);
        for (User member : members) {
            ensureMember(team, member, "MEMBER", now);
        }
    }

    private void ensureMember(Team team, User user, String role, LocalDateTime now) {
        TeamMember member = teamMemberRepository.findByTeamIdAndUserId(team.getId(), user.getId())
                .orElseGet(TeamMember::new);
        member.setTeamId(team.getId());
        member.setUserId(user.getId());
        member.setRole(role);
        member.setStatus(InvitationStatus.ACCEPTED);
        if (member.getInvitedAt() == null) {
            member.setInvitedAt(now);
        }
        if (member.getRespondedAt() == null) {
            member.setRespondedAt(now);
        }
        teamMemberRepository.save(member);
    }

    private void deleteTeamData(Long teamId) {
        blockerRepository.deleteByTeamId(teamId);
        blockerThemeReportRepository.deleteByTeamId(teamId);
        standupSummaryRepository.deleteByTeamId(teamId);
        weeklySummaryRepository.deleteByTeamId(teamId);
        standupRepository.deleteByTeamId(teamId);
        standupRepository.flush();
    }

    private int seedStandups(Team team, Map<DemoAccounts.Person, User> people, LocalDate today) {
        int count = 0;
        for (Map.Entry<DemoAccounts.Person, User> entry : people.entrySet()) {
            DemoAccounts.Person person = entry.getKey();
            User user = entry.getValue();
            for (int daysAgo = 13; daysAgo >= 0; daysAgo--) {
                if (shouldSkip(person.key(), daysAgo)) {
                    continue;
                }
                Standup standup = new Standup();
                standup.setTeamId(team.getId());
                standup.setUserId(user.getId());
                standup.setDate(today.minusDays(daysAgo));
                standup.setYesterdayText(workItem(person.key(), (13 - daysAgo + 6) % 7));
                standup.setTodayText(workItem(person.key(), (13 - daysAgo) % 7));
                standup.setBlockersText(blockersText(person.key(), daysAgo));
                Standup saved = standupRepository.save(standup);
                blockerService.syncFromStandup(saved);
                count++;
            }
        }
        return count;
    }

    private boolean shouldSkip(String key, int daysAgo) {
        return switch (key) {
            case "daniel" -> daysAgo == 0;
            case "sofia" -> daysAgo == 0 || daysAgo == 9;
            case "priya" -> daysAgo == 6;
            default -> false;
        };
    }

    private String workItem(String key, int index) {
        return WORK_ITEMS.get(key).get(index);
    }

    private String blockersText(String key, int daysAgo) {
        Map<Integer, String> byDay = BLOCKERS.get(key);
        if (byDay == null) {
            return "None";
        }
        return byDay.getOrDefault(daysAgo, "None");
    }

    private void resolveOldBlockers(Team team, User owner, LocalDate today) {
        LocalDate cutoff = today.minusDays(3);
        for (Blocker blocker : blockerRepository.findByTeamIdAndStatus(team.getId(), BlockerStatus.OPEN)) {
            if (blocker.getReportedOn().isBefore(cutoff)) {
                blocker.setStatus(BlockerStatus.RESOLVED);
                blocker.setResolvedAt(blocker.getReportedOn().plusDays(1).atTime(16, 0));
                blocker.setResolvedByUserId(owner.getId());
                blocker.setResolutionNote(RESOLUTION_NOTES.get(blocker.getText()));
                blockerRepository.save(blocker);
            }
        }
    }
}
