package com.specmatch.core.user;

import com.specmatch.core.audit.AuditService;
import com.specmatch.core.auth.RefreshTokenService;
import com.specmatch.core.auth.RevokeReason;
import com.specmatch.core.common.exception.ConflictException;
import com.specmatch.core.common.exception.ForbiddenOperationException;
import com.specmatch.core.common.exception.NotFoundException;
import com.specmatch.core.common.web.PageResponse;
import com.specmatch.core.common.web.Pageables;
import com.specmatch.core.security.AuthenticatedUser;
import com.specmatch.core.user.dto.CreateUserRequest;
import com.specmatch.core.user.dto.UserResponse;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.ArrayList;
import java.util.List;
import java.util.Set;

@Service
public class UserService {

    private static final Set<String> SORTABLE_PROPERTIES = Set.of("fullName", "email", "role", "status", "createdAt", "lastLoginAt");
    private static final Sort DEFAULT_SORT = Sort.by(Sort.Direction.DESC, "createdAt");

    private final UserRepository userRepository;
    private final UserMapper userMapper;
    private final PasswordEncoder passwordEncoder;
    private final RefreshTokenService refreshTokenService;
    private final AuditService auditService;

    public UserService(UserRepository userRepository,
                       UserMapper userMapper,
                       PasswordEncoder passwordEncoder,
                       RefreshTokenService refreshTokenService,
                       AuditService auditService) {
        this.userRepository = userRepository;
        this.userMapper = userMapper;
        this.passwordEncoder = passwordEncoder;
        this.refreshTokenService = refreshTokenService;
        this.auditService = auditService;
    }

    @Transactional(readOnly = true)
    public UserResponse getOwnProfile(AuthenticatedUser currentUser) {
        User user = findInOrganization(currentUser.userId(), currentUser);
        return userMapper.toOwnProfile(user);
    }

    @Transactional(readOnly = true)
    public PageResponse<UserResponse> search(AuthenticatedUser currentUser, UserRole role, String search, Pageable pageable) {
        Pageable safePageable = Pageables.sanitize(pageable, SORTABLE_PROPERTIES, DEFAULT_SORT);
        String term = (search == null || search.isBlank()) ? null : search.trim();
        Page<User> page = userRepository.search(currentUser.organizationId(), role, term, safePageable);

        List<UserResponse> content = new ArrayList<>();
        for (User user : page.getContent()) {
            content.add(userMapper.toMemberView(user));
        }
        return new PageResponse<>(content, page.getNumber(), page.getSize(), page.getTotalElements(),
                page.getTotalPages(), page.isFirst(), page.isLast());
    }

    @Transactional
    public UserResponse create(AuthenticatedUser currentUser, CreateUserRequest request) {
        String email = EmailNormalizer.normalize(request.email());
        if (userRepository.existsByEmail(email)) {
            throw new ConflictException("EMAIL_ALREADY_REGISTERED", "An account with this email already exists.");
        }
        User admin = findInOrganization(currentUser.userId(), currentUser);
        User user = new User(admin.getOrganization(), email, request.fullName().trim(),
                passwordEncoder.encode(request.password()), request.role());
        if (request.phone() != null && !request.phone().isBlank()) {
            user.setPhone(request.phone().trim());
        }
        userRepository.save(user);
        auditService.userCreated(currentUser, user);
        return userMapper.toMemberView(user);
    }

    @Transactional
    public UserResponse updateStatus(AuthenticatedUser currentUser, Long userId, UserStatus newStatus) {
        if (currentUser.userId().equals(userId)) {
            throw new ForbiddenOperationException("CANNOT_CHANGE_OWN_STATUS", "You cannot change your own account status.");
        }
        User user = findInOrganization(userId, currentUser);
        UserStatus previous = user.getStatus();
        if (previous == newStatus) {
            return userMapper.toMemberView(user);
        }
        user.setStatus(newStatus);
        if (newStatus == UserStatus.DISABLED) {
            // Kills every refresh token. Access tokens already issued stay valid until they expire
            // (max 15 min): the price of stateless JWTs. A deny-list in Redis would close that gap.
            refreshTokenService.revokeAllForUser(user.getId(), RevokeReason.USER_DISABLED);
        }
        auditService.userStatusChanged(currentUser, user, previous);
        return userMapper.toMemberView(user);
    }

    private User findInOrganization(Long userId, AuthenticatedUser currentUser) {
        return userRepository.findByIdAndOrganizationId(userId, currentUser.organizationId())
                .orElseThrow(() -> new NotFoundException("User", userId));
    }
}
