package com.specmatch.core.auth;

import com.specmatch.core.audit.AuditService;
import com.specmatch.core.auth.dto.AuthResponse;
import com.specmatch.core.auth.dto.LoginRequest;
import com.specmatch.core.auth.dto.RegisterRequest;
import com.specmatch.core.common.exception.ConflictException;
import com.specmatch.core.common.web.ClientInfo;
import com.specmatch.core.organization.Organization;
import com.specmatch.core.organization.OrganizationRepository;
import com.specmatch.core.organization.SlugGenerator;
import com.specmatch.core.security.IssuedAccessToken;
import com.specmatch.core.security.JwtTokenService;
import com.specmatch.core.user.EmailNormalizer;
import com.specmatch.core.user.User;
import com.specmatch.core.user.UserMapper;
import com.specmatch.core.user.UserRepository;
import com.specmatch.core.user.UserRole;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;
import java.util.Optional;
import java.util.UUID;

@Service
public class AuthService {

    private final UserRepository userRepository;
    private final OrganizationRepository organizationRepository;
    private final SlugGenerator slugGenerator;
    private final PasswordEncoder passwordEncoder;
    private final JwtTokenService jwtTokenService;
    private final RefreshTokenService refreshTokenService;
    private final UserMapper userMapper;
    private final AuditService auditService;
    private final Clock clock;

    /**
     * Hash of a random string, checked when the email is unknown. BCrypt takes ~250 ms; without this
     * dummy check, "unknown email" would answer much faster than "wrong password" and leak which emails exist.
     */
    private final String dummyPasswordHash;

    public AuthService(UserRepository userRepository,
                       OrganizationRepository organizationRepository,
                       SlugGenerator slugGenerator,
                       PasswordEncoder passwordEncoder,
                       JwtTokenService jwtTokenService,
                       RefreshTokenService refreshTokenService,
                       UserMapper userMapper,
                       AuditService auditService,
                       Clock clock) {
        this.userRepository = userRepository;
        this.organizationRepository = organizationRepository;
        this.slugGenerator = slugGenerator;
        this.passwordEncoder = passwordEncoder;
        this.jwtTokenService = jwtTokenService;
        this.refreshTokenService = refreshTokenService;
        this.userMapper = userMapper;
        this.auditService = auditService;
        this.clock = clock;
        this.dummyPasswordHash = passwordEncoder.encode(UUID.randomUUID().toString());
    }

    @Transactional
    public AuthResult register(RegisterRequest request, ClientInfo client) {
        String email = EmailNormalizer.normalize(request.email());
        if (userRepository.existsByEmail(email)) {
            throw new ConflictException("EMAIL_ALREADY_REGISTERED", "An account with this email already exists.");
        }
        String organizationName = request.organizationName().trim();
        Organization organization = organizationRepository.save(
                new Organization(organizationName, slugGenerator.uniqueSlugFor(organizationName)));

        User admin = new User(organization, email, request.fullName().trim(),
                passwordEncoder.encode(request.password()), UserRole.ADMIN);
        admin.setLastLoginAt(clock.instant());
        userRepository.save(admin);

        auditService.organizationRegistered(admin, client.ipAddress());
        return issueSession(admin, client);
    }

    @Transactional
    public AuthResult login(LoginRequest request, ClientInfo client) {
        String email = EmailNormalizer.normalize(request.email());
        Optional<User> found = userRepository.findByEmail(email);

        if (found.isEmpty()) {
            passwordEncoder.matches(request.password(), dummyPasswordHash);
            auditService.loginFailed(email, null, "UNKNOWN_EMAIL", client.ipAddress());
            throw new InvalidCredentialsException();
        }

        User user = found.get();
        if (!passwordEncoder.matches(request.password(), user.getPasswordHash())) {
            auditService.loginFailed(email, user, "BAD_PASSWORD", client.ipAddress());
            throw new InvalidCredentialsException();
        }
        if (!user.isActive()) {
            auditService.loginFailed(email, user, "ACCOUNT_DISABLED", client.ipAddress());
            throw new AccountDisabledException();
        }

        // If we ever raise the BCrypt cost or switch algorithms, users are migrated transparently at login.
        if (passwordEncoder.upgradeEncoding(user.getPasswordHash())) {
            user.setPasswordHash(passwordEncoder.encode(request.password()));
        }
        user.setLastLoginAt(clock.instant());
        auditService.loginSucceeded(user, client.ipAddress());
        return issueSession(user, client);
    }

    /** Not rolled back on InvalidRefreshTokenException: a detected token reuse must stay revoked. */
    @Transactional(noRollbackFor = InvalidRefreshTokenException.class)
    public AuthResult refresh(String rawRefreshToken, ClientInfo client) {
        RefreshTokenService.RotationResult rotation = refreshTokenService.rotate(rawRefreshToken, client);
        User user = rotation.user();
        IssuedAccessToken accessToken = jwtTokenService.issueAccessToken(user);
        return new AuthResult(toResponse(accessToken, user), rotation.refreshToken());
    }

    @Transactional
    public void logout(String rawRefreshToken) {
        if (rawRefreshToken == null || rawRefreshToken.isBlank()) {
            return;
        }
        refreshTokenService.revokeFamilyOf(rawRefreshToken, RevokeReason.LOGOUT);
    }

    private AuthResult issueSession(User user, ClientInfo client) {
        IssuedAccessToken accessToken = jwtTokenService.issueAccessToken(user);
        IssuedRefreshToken refreshToken = refreshTokenService.issueNewFamily(user, client);
        return new AuthResult(toResponse(accessToken, user), refreshToken);
    }

    private AuthResponse toResponse(IssuedAccessToken accessToken, User user) {
        return new AuthResponse(accessToken.value(), "Bearer", accessToken.expiresInSeconds(), userMapper.toOwnProfile(user));
    }
}
