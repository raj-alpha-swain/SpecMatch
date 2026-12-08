package com.specmatch.core.auth.dto;

import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

/** Creates a new organization (tenant) and its first ADMIN in one step. */
public record RegisterRequest(
        @NotBlank @Size(min = 2, max = 120) String organizationName,
        @NotBlank @Size(max = 120) String fullName,
        @NotBlank @Email @Size(max = 254) String email,
        @NotBlank @Size(min = 12, max = 128, message = "must be between 12 and 128 characters") String password) {

    @Override
    public String toString() {
        return "RegisterRequest[organizationName=" + organizationName + ", email=" + email + ", password=***]";
    }
}
