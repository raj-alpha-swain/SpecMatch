package com.specmatch.core.user.dto;

import com.specmatch.core.user.UserRole;
import com.specmatch.core.user.UserStatus;

import java.time.Instant;

public record UserResponse(
        Long id,
        String email,
        String fullName,
        UserRole role,
        UserStatus status,
        String phone,
        Long organizationId,
        String organizationName,
        Instant lastLoginAt,
        Instant createdAt) {
}
