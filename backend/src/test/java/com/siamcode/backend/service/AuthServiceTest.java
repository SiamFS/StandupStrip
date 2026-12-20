package com.siamcode.backend.service;

import com.siamcode.backend.dto.request.LoginRequest;
import com.siamcode.backend.dto.response.AuthResponse;
import com.siamcode.backend.dto.response.UserResponse;
import com.siamcode.backend.entity.User;
import com.siamcode.backend.exception.BadRequestException;
import com.siamcode.backend.exception.ResourceNotFoundException;
import com.siamcode.backend.exception.UnauthorizedException;
import com.siamcode.backend.repository.UserRepository;
import com.siamcode.backend.service.demo.DemoAccounts;
import com.siamcode.backend.util.JwtUtil;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.util.ReflectionTestUtils;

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

    private static User demoAccount(long id, String email) {
        User user = new User();
        user.setId(id);
        user.setEmail(email);
        user.setDemo(true);
        user.setVerified(true);
        return user;
    }

    @Test
    void demoLoginOwnerReturnsToken() {
        ReflectionTestUtils.setField(service, "demoEnabled", true);
        when(userRepository.findByEmailIgnoreCase(DemoAccounts.OWNER.email()))
                .thenReturn(Optional.of(demoAccount(3L, DemoAccounts.OWNER.email())));
        when(jwtUtil.generateToken(3L)).thenReturn("jwt");
        UserResponse profile = new UserResponse();
        when(userService.getUserById(eq(3L), eq(3L))).thenReturn(profile);

        AuthResponse response = service.demoLogin("OWNER");

        assertThat(response.getToken()).isEqualTo("jwt");
        assertThat(response.getUser()).isSameAs(profile);
    }

    @Test
    void demoLoginMemberReturnsToken() {
        ReflectionTestUtils.setField(service, "demoEnabled", true);
        when(userRepository.findByEmailIgnoreCase(DemoAccounts.MEMBER.email()))
                .thenReturn(Optional.of(demoAccount(4L, DemoAccounts.MEMBER.email())));
        when(jwtUtil.generateToken(4L)).thenReturn("jwt");
        UserResponse profile = new UserResponse();
        when(userService.getUserById(eq(4L), eq(4L))).thenReturn(profile);

        AuthResponse response = service.demoLogin(" member ");

        assertThat(response.getToken()).isEqualTo("jwt");
        assertThat(response.getUser()).isSameAs(profile);
    }

    @Test
    void demoLoginIsNotFoundWhenDisabled() {
        assertThatThrownBy(() -> service.demoLogin("OWNER"))
                .isInstanceOf(ResourceNotFoundException.class)
                .hasMessage("The demo is not available");

        verifyNoInteractions(userRepository);
    }

    @Test
    void demoLoginRejectsUnknownRole() {
        ReflectionTestUtils.setField(service, "demoEnabled", true);

        assertThatThrownBy(() -> service.demoLogin("ADMIN"))
                .isInstanceOf(BadRequestException.class)
                .hasMessage("Role must be OWNER or MEMBER");

        verifyNoInteractions(userRepository);
    }

    @Test
    void passwordResetForDemoUserSendsNothing() {
        User user = demoAccount(3L, DemoAccounts.OWNER.email());
        when(userRepository.findByEmailIgnoreCase(DemoAccounts.OWNER.email())).thenReturn(Optional.of(user));

        service.initiatePasswordReset(DemoAccounts.OWNER.email());

        assertThat(user.getPasswordResetToken()).isNull();
        verify(userRepository, never()).save(any());
        verifyNoInteractions(emailService);
    }
}
