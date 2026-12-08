package com.specmatch.core.audit;

import com.specmatch.core.security.AuthenticatedUser;
import com.specmatch.core.user.User;
import com.specmatch.core.user.UserStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

/**
 * Writes audit rows in their OWN transaction (REQUIRES_NEW). A failed login throws an exception
 * that rolls back the caller's transaction; the audit row of that failure must survive anyway.
 */
@Service
public class AuditService {

    private final AuditLogRepository repository;

    public AuditService(AuditLogRepository repository) {
        this.repository = repository;
    }

    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public void organizationRegistered(User admin, String ipAddress) {
        AuditLog log = new AuditLog(AuditAction.ORGANIZATION_REGISTERED, AuditOutcome.SUCCESS);
        log.setOrganizationId(admin.getOrganization().getId());
        log.setActorUserId(admin.getId());
        log.setTarget("ORGANIZATION", admin.getOrganization().getId());
        log.setIpAddress(ipAddress);
        repository.save(log);
    }

    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public void loginSucceeded(User user, String ipAddress) {
        AuditLog log = new AuditLog(AuditAction.LOGIN, AuditOutcome.SUCCESS);
        log.setOrganizationId(user.getOrganization().getId());
        log.setActorUserId(user.getId());
        log.setTarget("USER", user.getId());
        log.setIpAddress(ipAddress);
        repository.save(log);
    }

    /** @param user null when the email does not belong to any account */
    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public void loginFailed(String email, User user, String reason, String ipAddress) {
        AuditLog log = new AuditLog(AuditAction.LOGIN, AuditOutcome.FAILURE);
        if (user != null) {
            log.setOrganizationId(user.getOrganization().getId());
            log.setActorUserId(user.getId());
            log.setTarget("USER", user.getId());
        }
        log.setIpAddress(ipAddress);
        log.setDetails("email=" + email + "; reason=" + reason);
        repository.save(log);
    }

    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public void refreshTokenReuseDetected(User user, String familyId, String ipAddress) {
        AuditLog log = new AuditLog(AuditAction.REFRESH_TOKEN_REUSE_DETECTED, AuditOutcome.FAILURE);
        log.setOrganizationId(user.getOrganization().getId());
        log.setActorUserId(user.getId());
        log.setTarget("REFRESH_TOKEN_FAMILY", familyId);
        log.setIpAddress(ipAddress);
        log.setDetails("A rotated refresh token was presented again; the whole session family was revoked.");
        repository.save(log);
    }

    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public void userCreated(AuthenticatedUser actor, User created) {
        AuditLog log = new AuditLog(AuditAction.USER_CREATED, AuditOutcome.SUCCESS);
        log.setOrganizationId(actor.organizationId());
        log.setActorUserId(actor.userId());
        log.setTarget("USER", created.getId());
        log.setDetails("role=" + created.getRole());
        repository.save(log);
    }

    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public void userStatusChanged(AuthenticatedUser actor, User target, UserStatus previous) {
        AuditLog log = new AuditLog(AuditAction.USER_STATUS_CHANGED, AuditOutcome.SUCCESS);
        log.setOrganizationId(actor.organizationId());
        log.setActorUserId(actor.userId());
        log.setTarget("USER", target.getId());
        log.setDetails(previous + " -> " + target.getStatus());
        repository.save(log);
    }
}
