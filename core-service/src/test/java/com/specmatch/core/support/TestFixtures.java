package com.specmatch.core.support;

import com.specmatch.core.organization.Organization;
import com.specmatch.core.security.JwtProperties;
import com.specmatch.core.user.User;
import com.specmatch.core.user.UserRole;
import org.springframework.test.util.ReflectionTestUtils;

import java.time.Duration;

public final class TestFixtures {

    public static final JwtProperties JWT_PROPERTIES = new JwtProperties(
            "specmatch-core", "specmatch-api", Duration.ofMinutes(15), Duration.ofDays(7),
            null, null, "test-key", true);

    private TestFixtures() {
    }

    public static User user(Long userId, Long organizationId, UserRole role) {
        Organization organization = new Organization("Acme Procurement", "acme-procurement");
        ReflectionTestUtils.setField(organization, "id", organizationId);
        User user = new User(organization, "raj@acme.test", "Raj Sharma", "{bcrypt}stored-hash", role);
        ReflectionTestUtils.setField(user, "id", userId);
        return user;
    }
}
