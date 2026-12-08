package com.specmatch.core.auth;

import com.specmatch.core.audit.AuditService;
import com.specmatch.core.common.web.ClientInfo;
import com.specmatch.core.support.TestFixtures;
import com.specmatch.core.user.User;
import com.specmatch.core.user.UserRole;
import com.specmatch.core.user.UserStatus;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class RefreshTokenServiceTest {

    private static final Instant NOW = Instant.parse("2026-12-01T10:00:00Z");
    private static final ClientInfo CLIENT = new ClientInfo("127.0.0.1", "JUnit");

    @Mock
    private RefreshTokenRepository repository;
    @Mock
    private AuditService auditService;

    private RefreshTokenService service;
    private User user;

    @BeforeEach
    void setUp() {
        service = new RefreshTokenService(repository, TestFixtures.JWT_PROPERTIES, auditService, Clock.fixed(NOW, ZoneOffset.UTC));
        user = TestFixtures.user(42L, 7L, UserRole.ANALYST);
    }

    @Test
    void rotationRevokesOldTokenAndIssuesNewOneInSameFamily() {
        RefreshToken current = activeToken("raw-token-1");
        when(repository.findByTokenHashForUpdate(RefreshTokenService.hash("raw-token-1"))).thenReturn(Optional.of(current));

        RefreshTokenService.RotationResult result = service.rotate("raw-token-1", CLIENT);

        assertThat(current.getRevokeReason()).isEqualTo(RevokeReason.ROTATED);
        ArgumentCaptor<RefreshToken> saved = ArgumentCaptor.forClass(RefreshToken.class);
        verify(repository).save(saved.capture());
        assertThat(saved.getValue().getFamilyId()).isEqualTo("family-1");
        assertThat(saved.getValue().getTokenHash()).isEqualTo(RefreshTokenService.hash(result.refreshToken().value()));
        assertThat(result.refreshToken().value()).isNotEqualTo("raw-token-1");
        assertThat(result.refreshToken().expiresAt()).isEqualTo(NOW.plus(Duration.ofDays(7)));
    }

    @Test
    void presentingAnAlreadyRotatedTokenRevokesTheWholeFamily() {
        RefreshToken stolen = activeToken("raw-token-1");
        stolen.revoke(NOW.minusSeconds(30), RevokeReason.ROTATED);
        when(repository.findByTokenHashForUpdate(RefreshTokenService.hash("raw-token-1"))).thenReturn(Optional.of(stolen));

        assertThatThrownBy(() -> service.rotate("raw-token-1", CLIENT)).isInstanceOf(InvalidRefreshTokenException.class);

        verify(repository).revokeFamily("family-1", NOW, RevokeReason.REUSE_DETECTED);
        verify(auditService).refreshTokenReuseDetected(user, "family-1", "127.0.0.1");
        verify(repository, never()).save(any());
    }

    @Test
    void expiredTokenIsRejected() {
        RefreshToken expired = new RefreshToken(user, RefreshTokenService.hash("raw-token-1"), "family-1",
                NOW.minus(Duration.ofDays(8)), NOW.minusSeconds(1), "127.0.0.1", "JUnit");
        when(repository.findByTokenHashForUpdate(anyString())).thenReturn(Optional.of(expired));

        assertThatThrownBy(() -> service.rotate("raw-token-1", CLIENT)).isInstanceOf(InvalidRefreshTokenException.class);
        verify(repository, never()).save(any());
    }

    @Test
    void tokenOfDisabledUserIsRejected() {
        user.setStatus(UserStatus.DISABLED);
        when(repository.findByTokenHashForUpdate(anyString())).thenReturn(Optional.of(activeToken("raw-token-1")));

        assertThatThrownBy(() -> service.rotate("raw-token-1", CLIENT)).isInstanceOf(InvalidRefreshTokenException.class);
        verify(repository).revokeFamily("family-1", NOW, RevokeReason.USER_DISABLED);
    }

    @Test
    void unknownTokenIsRejected() {
        when(repository.findByTokenHashForUpdate(anyString())).thenReturn(Optional.empty());

        assertThatThrownBy(() -> service.rotate("made-up", CLIENT)).isInstanceOf(InvalidRefreshTokenException.class);
    }

    private RefreshToken activeToken(String rawValue) {
        return new RefreshToken(user, RefreshTokenService.hash(rawValue), "family-1",
                NOW.minusSeconds(60), NOW.plus(Duration.ofDays(1)), "127.0.0.1", "JUnit");
    }
}
