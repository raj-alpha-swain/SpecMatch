package com.specmatch.core.user;

import com.specmatch.core.user.dto.UserResponse;
import org.springframework.stereotype.Component;

/** Entity -> DTO. Hand-written on purpose: explicit, debuggable, and it decides what is masked. */
@Component
public class UserMapper {

    /** Full profile, used when users look at themselves. */
    public UserResponse toOwnProfile(User user) {
        return toResponse(user, user.getPhone());
    }

    /** Profile as seen by an admin listing members: sensitive values are masked. */
    public UserResponse toMemberView(User user) {
        return toResponse(user, maskPhone(user.getPhone()));
    }

    private UserResponse toResponse(User user, String phone) {
        return new UserResponse(
                user.getId(),
                user.getEmail(),
                user.getFullName(),
                user.getRole(),
                user.getStatus(),
                phone,
                user.getOrganization().getId(),
                user.getOrganization().getName(),
                user.getLastLoginAt(),
                user.getCreatedAt());
    }

    static String maskPhone(String phone) {
        if (phone == null || phone.isBlank()) {
            return null;
        }
        String digits = phone.replaceAll("[^0-9]", "");
        if (digits.length() <= 4) {
            return "****";
        }
        return "*".repeat(digits.length() - 4) + digits.substring(digits.length() - 4);
    }
}
