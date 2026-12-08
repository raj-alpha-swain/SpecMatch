package com.specmatch.core.auth;

import com.specmatch.core.audit.AuditService;
import com.specmatch.core.auth.dto.LoginRequest;
import com.specmatch.core.common.web.ClientInfo;
import com.specmatch.core.organization.OrganizationRepository;
import com.specmatch.core.organization.SlugGenerator;
import com.specmatch.core.security.IssuedAccessToken;
import com.specmatch.core.security.JwtTokenService;
import com.specmatch.core.support.TestFixtures;
import com.specmatch.core.user.User;
import com.specmatch.core.user.UserMapper;
import com.specmatch.core.user.UserRepository;
import com.specmatch.core.user.UserRole;
import com.specmatch.core.user.UserStatus;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.security.crypto.password.PasswordEncoder;

import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class AuthServiceTest {

    private static final Instant NOW = Instant.parse("2026-12-01T10:00:00Z");
    private static final ClientInfo CLIENT = new ClientInfo("127.0.0.1", "JUnit");

    @Mock
    private UserRepository userRepository;
    @Mock
    private OrganizationRepository organizationRepository;
    @Mock
    private SlugGenerator slugGenerator;
    @Mock
    private PasswordEncoder passwordEncoder;
    @Mock
    private JwtTokenService jwtTokenService;
    @Mock
    private RefreshTokenService refreshTokenService;
    @Mock
    private AuditService auditService;

    private AuthService authService;
    private User user;

    @BeforeEach
    void setUp() {
        authService = new AuthService(userRepository, organizationRepository, slugGenerator, passwordEncoder,
                jwtTokenService, refreshTokenService, new UserMapper(), auditService, Clock.fixed(NOW, ZoneOffset.UTC));
        user = TestFixtures.user(42L, 7L, UserRole.ANALYST);
    }

    @Test
    void unknownEmailGetsGenericErrorAndIsAudited() {
        when(userRepository.findByEmail("ghost@acme.test")).thenReturn(Optional.empty());

        assertThatThrownBy(() -> authService.login(new LoginRequest("  Ghost@Acme.test ", "some-password-123"), CLIENT))
                .isInstanceOf(InvalidCredentialsException.class);

        verify(auditService).loginFailed("ghost@acme.test", null, "UNKNOWN_EMAIL", "127.0.0.1");
        verifyNoInteractions(jwtTokenService, refreshTokenService);
    }

    @Test
    void wrongPasswordGetsTheSameGenericError() {
        when(userRepository.findByEmail("raj@acme.test")).thenReturn(Optional.of(user));
        when(passwordEncoder.matches("wrong-password-1", "{bcrypt}stored-hash")).thenReturn(false);

        assertThatThrownBy(() -> authService.login(new LoginRequest("raj@acme.test", "wrong-password-1"), CLIENT))
                .isInstanceOf(InvalidCredentialsException.class)
                .hasMessage("Email or password is incorrect.");

        verify(auditService).loginFailed("raj@acme.test", user, "BAD_PASSWORD", "127.0.0.1");
        verifyNoInteractions(jwtTokenService, refreshTokenService);
    }

    @Test
    void disabledAccountCannotLogIn() {
        user.setStatus(UserStatus.DISABLED);
        when(userRepository.findByEmail("raj@acme.test")).thenReturn(Optional.of(user));
        when(passwordEncoder.matches("correct-password", "{bcrypt}stored-hash")).thenReturn(true);

        assertThatThrownBy(() -> authService.login(new LoginRequest("raj@acme.test", "correct-password"), CLIENT))
                .isInstanceOf(AccountDisabledException.class);

        verifyNoInteractions(jwtTokenService, refreshTokenService);
    }

    @Test
    void successfulLoginIssuesAccessAndRefreshTokens() {
        when(userRepository.findByEmail("raj@acme.test")).thenReturn(Optional.of(user));
        when(passwordEncoder.matches("correct-password", "{bcrypt}stored-hash")).thenReturn(true);
        when(jwtTokenService.issueAccessToken(user)).thenReturn(new IssuedAccessToken("access-jwt", NOW.plusSeconds(900), 900));
        when(refreshTokenService.issueNewFamily(user, CLIENT)).thenReturn(new IssuedRefreshToken("opaque-refresh", NOW.plusSeconds(3600)));

        AuthResult result = authService.login(new LoginRequest("raj@acme.test", "correct-password"), CLIENT);

        assertThat(result.body().accessToken()).isEqualTo("access-jwt");
        assertThat(result.body().tokenType()).isEqualTo("Bearer");
        assertThat(result.body().user().id()).isEqualTo(42L);
        assertThat(result.refreshToken().value()).isEqualTo("opaque-refresh");
        assertThat(user.getLastLoginAt()).isEqualTo(NOW);
        verify(auditService).loginSucceeded(user, "127.0.0.1");
    }
}
