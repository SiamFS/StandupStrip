package com.siamcode.backend.service;

import java.time.Clock;
import java.time.ZoneId;
import com.siamcode.backend.entity.User;
import com.siamcode.backend.exception.ForbiddenException;
import com.siamcode.backend.repository.StandupRepository;
import com.siamcode.backend.repository.TeamRepository;
import com.siamcode.backend.repository.UserRepository;
import com.siamcode.backend.service.demo.DemoGuard;
import org.junit.jupiter.api.Test;

import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

class ReminderServiceTest {

    private static final long DEMO = 12L;

    private final EmailService emailService = mock(EmailService.class);
    private final TeamService teamService = mock(TeamService.class);
    private final TeamRepository teamRepository = mock(TeamRepository.class);
    private final UserRepository userRepository = mock(UserRepository.class);
    private final StandupRepository standupRepository = mock(StandupRepository.class);
    private final ReminderService service = new ReminderService(emailService, teamService, teamRepository,
            userRepository, standupRepository, Clock.system(ZoneId.of("Asia/Dhaka")),
            new DemoGuard(userRepository));

    private void stubDemoUser() {
        User user = new User();
        user.setId(DEMO);
        user.setDemo(true);
        when(userRepository.findById(DEMO)).thenReturn(Optional.of(user));
    }

    @Test
    void demoUserCannotRemindOneMember() {
        stubDemoUser();

        assertThatThrownBy(() -> service.sendReminderToMember(5L, 9L, DEMO))
                .isInstanceOf(ForbiddenException.class)
                .hasMessage("This isn't available in the demo");

        verifyNoInteractions(teamRepository, emailService);
    }

    @Test
    void demoUserCannotRemindAllPending() {
        stubDemoUser();

        assertThatThrownBy(() -> service.sendReminderToAllPending(5L, DEMO))
                .isInstanceOf(ForbiddenException.class)
                .hasMessage("This isn't available in the demo");

        verifyNoInteractions(teamRepository, emailService);
    }
}
