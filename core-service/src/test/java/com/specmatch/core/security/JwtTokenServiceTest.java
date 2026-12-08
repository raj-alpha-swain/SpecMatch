package com.specmatch.core.security;

import com.specmatch.core.support.TestFixtures;
import com.specmatch.core.user.User;
import com.specmatch.core.user.UserRole;
import org.junit.jupiter.api.Test;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.jwt.JwtDecoder;
import org.springframework.security.oauth2.jwt.JwtException;
import org.springframework.security.oauth2.jwt.JwtValidationException;

import java.time.Clock;
import java.time.Duration;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class JwtTokenServiceTest {

    private final JwtConfig jwtConfig = new JwtConfig();
    private final Clock clock = Clock.systemUTC();

    @Test
    void accessTokenCarriesUserTenantAndRoleClaims() {
        JwtKeyProvider keys = new JwtKeyProvider(TestFixtures.JWT_PROPERTIES);
        JwtTokenService tokenService = new JwtTokenService(jwtConfig.jwtEncoder(keys), keys, TestFixtures.JWT_PROPERTIES, clock);
        User user = TestFixtures.user(42L, 7L, UserRole.ANALYST);

        IssuedAccessToken issued = tokenService.issueAccessToken(user);
        Jwt jwt = jwtConfig.jwtDecoder(keys, TestFixtures.JWT_PROPERTIES).decode(issued.value());

        assertThat(jwt.getSubject()).isEqualTo("42");
        assertThat(jwt.getClaimAsString(TokenClaims.ROLE)).isEqualTo("ANALYST");
        assertThat(jwt.getAudience()).containsExactly("specmatch-api");
        assertThat(jwt.getHeaders()).containsEntry("kid", keys.keyId());
        assertThat(issued.expiresInSeconds()).isEqualTo(900);

        AuthenticatedUser caller = AuthenticatedUser.from(jwt);
        assertThat(caller.userId()).isEqualTo(42L);
        assertThat(caller.organizationId()).isEqualTo(7L);
        assertThat(caller.role()).isEqualTo(UserRole.ANALYST);
    }

    @Test
    void tokenIssuedForAnotherAudienceIsRejected() {
        JwtKeyProvider keys = new JwtKeyProvider(TestFixtures.JWT_PROPERTIES);
        JwtProperties otherAudience = new JwtProperties("specmatch-core", "some-other-api",
                Duration.ofMinutes(15), Duration.ofDays(7), null, null, "test-key", true);
        JwtTokenService tokenService = new JwtTokenService(jwtConfig.jwtEncoder(keys), keys, otherAudience, clock);
        String token = tokenService.issueAccessToken(TestFixtures.user(1L, 1L, UserRole.ADMIN)).value();

        JwtDecoder decoder = jwtConfig.jwtDecoder(keys, TestFixtures.JWT_PROPERTIES);

        assertThatThrownBy(() -> decoder.decode(token)).isInstanceOf(JwtValidationException.class);
    }

    @Test
    void tokenSignedWithAnotherKeyIsRejected() {
        JwtKeyProvider attackerKeys = new JwtKeyProvider(TestFixtures.JWT_PROPERTIES);
        JwtKeyProvider realKeys = new JwtKeyProvider(TestFixtures.JWT_PROPERTIES);
        JwtTokenService attackerTokens = new JwtTokenService(
                jwtConfig.jwtEncoder(attackerKeys), attackerKeys, TestFixtures.JWT_PROPERTIES, clock);
        String forged = attackerTokens.issueAccessToken(TestFixtures.user(1L, 1L, UserRole.ADMIN)).value();

        JwtDecoder decoder = jwtConfig.jwtDecoder(realKeys, TestFixtures.JWT_PROPERTIES);

        assertThatThrownBy(() -> decoder.decode(forged)).isInstanceOf(JwtException.class);
    }
}
