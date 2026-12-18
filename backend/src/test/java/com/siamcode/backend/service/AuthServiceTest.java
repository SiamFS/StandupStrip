package com.siamcode.backend.service;

import com.siamcode.backend.dto.request.LoginRequest;
import com.siamcode.backend.dto.response.AuthResponse;
import com.siamcode.backend.dto.response.UserResponse;
import com.siamcode.backend.entity.User;
import com.siamcode.backend.exception.UnauthorizedException;
import com.siamcode.backend.repository.UserRepository;
import com.siamcode.backend.util.JwtUtil;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.security.crypto.password.PasswordEncoder;

import java.time.LocalDateTime;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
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

    private static LoginRequest login(String email, String password) {
        LoginRequest request = new LoginRequest();
        request.setEmail(email);
        request.setPassword(password);
        return request;
    }

    private static User account(boolean verified) {
        User user = new User();
        user.setId(9L);
        user.setEmail("alex@example.com");
        user.setPasswordHash("stored-hash");
        user.setVerified(verified);
        return user;
    }

    @Test
    void loginUnknownEmailLooksLikeWrongPassword() {
        when(userRepository.findByEmailIgnoreCase("nobody@example.com")).thenReturn(Optional.empty());
        when(passwordEncoder.encode(anyString())).thenReturn("dummy-hash");

        assertThatThrownBy(() -> service.login(login("nobody@example.com", "secret123")))
                .isInstanceOf(UnauthorizedException.class)
                .hasMessage("Invalid email or password");

        // The password is still hashed, so an unknown email is not answered faster
        verify(passwordEncoder).matches("secret123", "dummy-hash");
        verifyNoInteractions(jwtUtil);
    }

    @Test
    void loginWrongPasswordIsRejected() {
        when(userRepository.findByEmailIgnoreCase("alex@example.com")).thenReturn(Optional.of(account(true)));
        when(passwordEncoder.matches("wrong", "stored-hash")).thenReturn(false);

        assertThatThrownBy(() -> service.login(login("alex@example.com", "wrong")))
                .isInstanceOf(UnauthorizedException.class)
                .hasMessage("Invalid email or password");
        verifyNoInteractions(jwtUtil);
    }

    @Test
    void loginUnverifiedWithWrongPasswordDoesNotRevealTheAccount() {
        when(userRepository.findByEmailIgnoreCase("alex@example.com")).thenReturn(Optional.of(account(false)));
        when(passwordEncoder.matches("wrong", "stored-hash")).thenReturn(false);

        assertThatThrownBy(() -> service.login(login("alex@example.com", "wrong")))
                .isInstanceOf(UnauthorizedException.class)
                .hasMessage("Invalid email or password");
    }

    @Test
    void loginUnverifiedWithRightPasswordAsksToVerify() {
        when(userRepository.findByEmailIgnoreCase("alex@example.com")).thenReturn(Optional.of(account(false)));
        when(passwordEncoder.matches("secret123", "stored-hash")).thenReturn(true);

        assertThatThrownBy(() -> service.login(login("alex@example.com", "secret123")))
                .isInstanceOf(UnauthorizedException.class)
                .hasMessage("Email not verified. Please check your inbox.");
        verifyNoInteractions(jwtUtil);
    }

    @Test
    void loginWithRightPasswordReturnsToken() {
        when(userRepository.findByEmailIgnoreCase("alex@example.com")).thenReturn(Optional.of(account(true)));
        when(passwordEncoder.matches("secret123", "stored-hash")).thenReturn(true);
        when(jwtUtil.generateToken(9L)).thenReturn("jwt");
        UserResponse profile = new UserResponse();
        when(userService.getUserById(eq(9L), eq(9L))).thenReturn(profile);

        AuthResponse response = service.login(login("alex@example.com", "secret123"));

        assertThat(response.getToken()).isEqualTo("jwt");
        assertThat(response.getUser()).isSameAs(profile);
        verify(passwordEncoder, never()).encode(anyString());
    }
}
