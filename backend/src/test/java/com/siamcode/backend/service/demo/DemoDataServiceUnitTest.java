package com.siamcode.backend.service.demo;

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
import org.junit.jupiter.api.Test;
import org.springframework.security.crypto.password.PasswordEncoder;

import java.time.Clock;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

class DemoDataServiceUnitTest {

    private final UserRepository userRepository = mock(UserRepository.class);
    private final PasswordEncoder passwordEncoder = mock(PasswordEncoder.class);
    private final DemoDataService service = new DemoDataService(
            userRepository,
            mock(TeamRepository.class),
            mock(TeamMemberRepository.class),
            mock(StandupRepository.class),
            mock(StandupSummaryRepository.class),
            mock(WeeklySummaryRepository.class),
            mock(BlockerRepository.class),
            mock(BlockerThemeReportRepository.class),
            mock(BlockerService.class),
            passwordEncoder,
            Clock.systemDefaultZone());

    @Test
    void realAccountWithDemoEmailStopsSeed() {
        User realUser = new User();
        realUser.setId(1L);
        realUser.setEmail(DemoAccounts.OWNER.email());
        realUser.setDemo(false);
        when(userRepository.findByEmailIgnoreCase(DemoAccounts.OWNER.email())).thenReturn(Optional.of(realUser));

        assertThatThrownBy(service::reset)
                .isInstanceOf(IllegalStateException.class)
                .hasMessage("Demo email " + DemoAccounts.OWNER.email()
                        + " belongs to a real account; demo data not seeded");
    }
}
