package com.specmatch.core.auth;

import com.specmatch.core.audit.AuditService;
import com.specmatch.core.common.web.ClientInfo;
import com.specmatch.core.security.JwtProperties;
import com.specmatch.core.user.User;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.security.SecureRandom;
import java.time.Clock;
import java.time.Instant;
import java.util.Base64;
import java.util.HexFormat;
import java.util.UUID;

/**
 * Refresh token lifecycle: issue, rotate on every use, revoke.
 * <p>
 * Reuse detection: after rotation the old token is marked revoked. If anyone presents a revoked
 * token again, either the legitimate user or an attacker holds a stolen copy. We cannot tell
 * which, so the entire family (that login session on that device) is revoked and both must log in again.
 */
@Service
public class RefreshTokenService {

    private static final int TOKEN_BYTES = 32;

    private final RefreshTokenRepository repository;
    private final JwtProperties jwtProperties;
    private final AuditService auditService;
    private final Clock clock;
    private final SecureRandom secureRandom = new SecureRandom();

    public RefreshTokenService(RefreshTokenRepository repository,
                               JwtProperties jwtProperties,
                               AuditService auditService,
                               Clock clock) {
        this.repository = repository;
        this.jwtProperties = jwtProperties;
        this.auditService = auditService;
        this.clock = clock;
    }

    /** Starts a new family (a new login). */
    @Transactional
    public IssuedRefreshToken issueNewFamily(User user, ClientInfo client) {
        return issue(user, UUID.randomUUID().toString(), client);
    }

    /**
     * Validates the presented token and replaces it with a new one in the same family.
     * {@code noRollbackFor}: when reuse is detected we revoke the family AND throw; the revocation must commit.
     */
    @Transactional(noRollbackFor = InvalidRefreshTokenException.class)
    public RotationResult rotate(String rawToken, ClientInfo client) {
        RefreshToken current = repository.findByTokenHashForUpdate(hash(rawToken))
                .orElseThrow(() -> new InvalidRefreshTokenException("Refresh token is not recognized."));
        Instant now = clock.instant();
        User user = current.getUser();

        if (current.isRevoked()) {
            repository.revokeFamily(current.getFamilyId(), now, RevokeReason.REUSE_DETECTED);
            auditService.refreshTokenReuseDetected(user, current.getFamilyId(), client.ipAddress());
            throw new InvalidRefreshTokenException("Refresh token was already used. Please sign in again.");
        }
        if (current.isExpired(now)) {
            throw new InvalidRefreshTokenException("Refresh token has expired. Please sign in again.");
        }
        if (!user.isActive()) {
            repository.revokeFamily(current.getFamilyId(), now, RevokeReason.USER_DISABLED);
            throw new InvalidRefreshTokenException("This account has been disabled.");
        }

        current.revoke(now, RevokeReason.ROTATED);
        IssuedRefreshToken next = issue(user, current.getFamilyId(), client);
        return new RotationResult(user, next);
    }

    /** Logout: revoke the whole family of the presented token. Unknown tokens are ignored (idempotent). */
    @Transactional
    public void revokeFamilyOf(String rawToken, RevokeReason reason) {
        repository.findByTokenHash(hash(rawToken))
                .ifPresent(token -> repository.revokeFamily(token.getFamilyId(), clock.instant(), reason));
    }

    @Transactional
    public void revokeAllForUser(Long userId, RevokeReason reason) {
        repository.revokeAllForUser(userId, clock.instant(), reason);
    }

    private IssuedRefreshToken issue(User user, String familyId, ClientInfo client) {
        byte[] randomBytes = new byte[TOKEN_BYTES];
        secureRandom.nextBytes(randomBytes);
        String rawToken = Base64.getUrlEncoder().withoutPadding().encodeToString(randomBytes);

        Instant now = clock.instant();
        Instant expiresAt = now.plus(jwtProperties.refreshTokenTtl());
        RefreshToken token = new RefreshToken(user, hash(rawToken), familyId, now, expiresAt,
                client.ipAddress(), client.userAgent());
        repository.save(token);
        return new IssuedRefreshToken(rawToken, expiresAt);
    }

    static String hash(String rawToken) {
        try {
            MessageDigest digest = MessageDigest.getInstance("SHA-256");
            return HexFormat.of().formatHex(digest.digest(rawToken.getBytes(StandardCharsets.UTF_8)));
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException("SHA-256 is not available in this JVM", e);
        }
    }

    public record RotationResult(User user, IssuedRefreshToken refreshToken) {
    }
}
