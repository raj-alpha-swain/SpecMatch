package com.specmatch.core.user;

import com.specmatch.core.common.web.PageResponse;
import com.specmatch.core.config.OpenApiConfig;
import com.specmatch.core.security.AuthenticatedUser;
import com.specmatch.core.user.dto.CreateUserRequest;
import com.specmatch.core.user.dto.UpdateUserStatusRequest;
import com.specmatch.core.user.dto.UserResponse;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import org.springdoc.core.annotations.ParameterObject;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.data.web.PageableDefault;
import org.springframework.http.HttpStatus;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/users")
@Tag(name = "Users", description = "Members of the caller's organization")
@SecurityRequirement(name = OpenApiConfig.BEARER_SCHEME)
public class UserController {

    private final UserService userService;

    public UserController(UserService userService) {
        this.userService = userService;
    }

    @GetMapping("/me")
    @Operation(summary = "Profile of the authenticated user")
    public UserResponse me(@AuthenticationPrincipal Jwt jwt) {
        return userService.getOwnProfile(AuthenticatedUser.from(jwt));
    }

    @GetMapping
    @PreAuthorize("hasRole('ADMIN')")
    @Operation(summary = "List members (filter by role, search by name/email, sort, paginate)")
    public PageResponse<UserResponse> list(@AuthenticationPrincipal Jwt jwt,
                                           @RequestParam(name = "role", required = false) UserRole role,
                                           @RequestParam(name = "q", required = false) String search,
                                           @ParameterObject
                                           @PageableDefault(size = 20, sort = "createdAt", direction = Sort.Direction.DESC)
                                           Pageable pageable) {
        return userService.search(AuthenticatedUser.from(jwt), role, search, pageable);
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    @PreAuthorize("hasRole('ADMIN')")
    @Operation(summary = "Add a member to the organization")
    public UserResponse create(@AuthenticationPrincipal Jwt jwt, @Valid @RequestBody CreateUserRequest request) {
        return userService.create(AuthenticatedUser.from(jwt), request);
    }

    @PatchMapping("/{userId}/status")
    @PreAuthorize("hasRole('ADMIN')")
    @Operation(summary = "Enable or disable a member (disabling revokes their refresh tokens)")
    public UserResponse updateStatus(@AuthenticationPrincipal Jwt jwt,
                                     @PathVariable("userId") Long userId,
                                     @Valid @RequestBody UpdateUserStatusRequest request) {
        return userService.updateStatus(AuthenticatedUser.from(jwt), userId, request.status());
    }
}
