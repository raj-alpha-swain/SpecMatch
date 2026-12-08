package com.specmatch.core.security;

import com.specmatch.core.user.User;
import org.springframework.security.oauth2.jose.jws.SignatureAlgorithm;
import org.springframework.security.oauth2.jwt.JwsHeader;
import org.springframework.security.oauth2.jwt.JwtClaimsSet;
import org.springframework.security.oauth2.jwt.JwtEncoder;
import org.springframework.security.oauth2.jwt.JwtEncoderParameters;
import org.springframework.stereotype.Service;

import java.time.Clock;
import java.time.Instant;
import java.util.List;
import java.util.UUID;

/** Issues short-lived RS256 access tokens for users. */
@Service
public class JwtTokenService {

    private final JwtEncoder jwtEncoder;
    private final JwtKeyProvider keyProvider;
    private final JwtProperties properties;
    private final Clock clock;

    public JwtTokenService(JwtEncoder jwtEncoder, JwtKeyProvider keyProvider, JwtProperties properties, Clock clock) {
        this.jwtEncoder = jwtEncoder;
        this.keyProvider = keyProvider;
        this.properties = properties;
        this.clock = clock;
    }

    public IssuedAccessToken issueAccessToken(User user) {
        Instant issuedAt = clock.instant();
        Instant expiresAt = issuedAt.plus(properties.accessTokenTtl());

        JwtClaimsSet claims = JwtClaimsSet.builder()
                .issuer(properties.issuer())
                .audience(List.of(properties.audience()))
                .subject(String.valueOf(user.getId()))
                .issuedAt(issuedAt)
                .expiresAt(expiresAt)
                .id(UUID.randomUUID().toString())
                .claim(TokenClaims.ORGANIZATION_ID, user.getOrganization().getId())
                .claim(TokenClaims.ROLE, user.getRole().name())
                .claim(TokenClaims.NAME, user.getFullName())
                .claim(TokenClaims.TOKEN_TYPE, TokenClaims.TOKEN_TYPE_ACCESS)
                .build();

        JwsHeader header = JwsHeader.with(SignatureAlgorithm.RS256).keyId(keyProvider.keyId()).build();
        String token = jwtEncoder.encode(JwtEncoderParameters.from(header, claims)).getTokenValue();
        return new IssuedAccessToken(token, expiresAt, properties.accessTokenTtl().toSeconds());
    }
}
