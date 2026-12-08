package com.specmatch.core.user.dto;

import com.specmatch.core.user.UserStatus;
import jakarta.validation.constraints.NotNull;

public record UpdateUserStatusRequest(@NotNull UserStatus status) {
}
