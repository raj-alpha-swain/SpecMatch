package com.specmatch.core.user.dto;

import com.specmatch.core.user.UserRole;
import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

/** Admin adds a teammate (ADMIN, ANALYST or VIEWER) with an initial password. */
public record CreateUserRequest(
        @NotBlank @Size(max = 120) String fullName,
        @NotBlank @Email @Size(max = 254) String email,
        @NotNull UserRole role,
        @NotBlank @Size(min = 12, max = 128, message = "must be between 12 and 128 characters") String password,
        @Pattern(regexp = "^\\+?[0-9 ()-]{7,20}$", message = "must be a valid phone number") String phone) {
}
