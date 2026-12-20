package com.siamcode.backend.service;

import com.siamcode.backend.dto.response.UserResponse;
import com.siamcode.backend.entity.User;
import com.siamcode.backend.exception.ForbiddenException;
import com.siamcode.backend.repository.UserRepository;
import com.siamcode.backend.service.demo.DemoGuard;
import com.siamcode.backend.util.EntityMapper;
import org.junit.jupiter.api.Test;
import org.springframework.security.crypto.password.PasswordEncoder;

import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class UserServiceTest {

    private static final long USER = 9L;
    private static final long OTHER = 7L;

    private final UserRepository userRepository = mock(UserRepository.class);
    private final PasswordEncoder passwordEncoder = mock(PasswordEncoder.class);
    private final UserService service = new UserService(userRepository, passwordEncoder, new EntityMapper(),
            new DemoGuard(userRepository));

    @Test
    void updateUserRejectsOtherUser() {
        assertThatThrownBy(() -> service.updateUser(USER, "New Name", OTHER))
                .isInstanceOf(ForbiddenException.class)
                .hasMessage("You can only update your own profile");

        verify(userRepository, never()).save(any());
    }

    @Test
    void updateUserTrimsAndSavesOwnName() {
        User user = new User();
        user.setId(USER);
        user.setName("Old Name");
        when(userRepository.findById(USER)).thenReturn(Optional.of(user));
        when(userRepository.save(any(User.class))).thenAnswer(invocation -> invocation.getArgument(0));

        UserResponse response = service.updateUser(USER, "  New Name  ", USER);

        assertThat(user.getName()).isEqualTo("New Name");
        assertThat(response.getName()).isEqualTo("New Name");
        verify(userRepository).save(user);
    }

    @Test
    void demoUserCannotUpdateProfile() {
        User user = new User();
        user.setId(USER);
        user.setDemo(true);
        when(userRepository.findById(USER)).thenReturn(Optional.of(user));

        assertThatThrownBy(() -> service.updateUser(USER, "New Name", USER))
                .isInstanceOf(ForbiddenException.class)
                .hasMessage("This isn't available in the demo");

        verify(userRepository, never()).save(any());
    }

    @Test
    void getUserRejectsOtherUser() {
        assertThatThrownBy(() -> service.getUserById(USER, OTHER))
                .isInstanceOf(ForbiddenException.class)
                .hasMessage("You can only view your own profile");

        verify(userRepository, never()).findById(any());
    }
}
