package com.siamcode.backend.service;

import com.siamcode.backend.entity.User;
import com.siamcode.backend.repository.UserRepository;
import com.siamcode.backend.util.JwtUtil;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.security.crypto.password.PasswordEncoder;

import java.time.LocalDateTime;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

class AuthServiceTest {

    private final UserService userService = mock(UserService.class);
    private final UserRepository userRepository = mock(UserRepository.class);
    private final EmailService emailService = mock(EmailService.class);
    private final PasswordEncoder passwordEncoder = mock(PasswordEncoder.class);
    private final JwtUtil jwtUtil = mock(JwtUtil.class);
    private final AuthService service = new AuthService(userService, userRepository, emailService, passwordEncoder,
            jwtUtil);

    @Test
    void forgotPasswordUnknownEmailSendsNothing() {
        when(userRepository.findByEmailIgnoreCase("nobody@example.com")).thenReturn(Optional.empty());

        service.initiatePasswordReset("nobody@example.com");

        verify(userRepository, never()).save(any());
        verifyNoInteractions(emailService);
    }

    @Test
    void forgotPasswordKnownEmailSavesTokenAndSendsEmail() {
        User user = new User();
        user.setId(9L);
        user.setName("Alex");
        user.setEmail("alex@example.com");
        when(userRepository.findByEmailIgnoreCase("alex@example.com")).thenReturn(Optional.of(user));
        when(userRepository.save(any(User.class))).thenAnswer(invocation -> invocation.getArgument(0));

        service.initiatePasswordReset("alex@example.com");

        assertThat(user.getPasswordResetToken()).isNotBlank();
        assertThat(user.getTokenExpiry()).isAfter(LocalDateTime.now());
        verify(userRepository).save(user);
        ArgumentCaptor<String> token = ArgumentCaptor.forClass(String.class);
        verify(emailService).sendPasswordResetEmail(org.mockito.ArgumentMatchers.eq("alex@example.com"),
                org.mockito.ArgumentMatchers.eq("Alex"), token.capture());
        assertThat(token.getValue()).isEqualTo(user.getPasswordResetToken());
    }

    @Test
    void resetPasswordWithValidTokenUpdatesHash() {
        User user = new User();
        user.setId(9L);
        user.setPasswordResetToken("tok");
        user.setTokenExpiry(LocalDateTime.now().plusMinutes(30));
        when(userRepository.findByPasswordResetToken("tok")).thenReturn(Optional.of(user));
        when(passwordEncoder.encode("newpassword")).thenReturn("hashed");
        when(userRepository.save(any(User.class))).thenAnswer(invocation -> invocation.getArgument(0));

        service.resetPassword("tok", "newpassword");

        assertThat(user.getPasswordHash()).isEqualTo("hashed");
        assertThat(user.getPasswordResetToken()).isNull();
        verify(userRepository).save(user);
    }
}
