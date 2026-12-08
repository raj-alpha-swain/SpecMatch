package com.specmatch.core.auth;

import com.specmatch.core.auth.dto.AuthResponse;
import com.specmatch.core.auth.dto.LoginRequest;
import com.specmatch.core.auth.dto.RegisterRequest;
import com.specmatch.core.common.web.ClientInfo;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/auth")
@Tag(name = "Authentication", description = "Register, login, token refresh and logout")
public class AuthController {

    private final AuthService authService;
    private final RefreshTokenCookies refreshTokenCookies;

    public AuthController(AuthService authService, RefreshTokenCookies refreshTokenCookies) {
        this.authService = authService;
        this.refreshTokenCookies = refreshTokenCookies;
    }

    @PostMapping("/register")
    @Operation(summary = "Create an organization and its first admin; returns an access token and sets the refresh cookie")
    public ResponseEntity<AuthResponse> register(@Valid @RequestBody RegisterRequest request,
                                                 HttpServletRequest httpRequest) {
        AuthResult result = authService.register(request, ClientInfo.from(httpRequest));
        return withRefreshCookie(ResponseEntity.status(HttpStatus.CREATED), result);
    }

    @PostMapping("/login")
    @Operation(summary = "Exchange email + password for an access token; sets the refresh cookie")
    public ResponseEntity<AuthResponse> login(@Valid @RequestBody LoginRequest request,
                                              HttpServletRequest httpRequest) {
        AuthResult result = authService.login(request, ClientInfo.from(httpRequest));
        return withRefreshCookie(ResponseEntity.ok(), result);
    }

    @PostMapping("/refresh")
    @Operation(summary = "Rotate the refresh cookie and return a fresh access token")
    public ResponseEntity<AuthResponse> refresh(HttpServletRequest httpRequest) {
        String rawToken = refreshTokenCookies.read(httpRequest)
                .orElseThrow(() -> new InvalidRefreshTokenException("No refresh token cookie was sent."));
        AuthResult result = authService.refresh(rawToken, ClientInfo.from(httpRequest));
        return withRefreshCookie(ResponseEntity.ok(), result);
    }

    @PostMapping("/logout")
    @Operation(summary = "Revoke the current session and clear the refresh cookie")
    public ResponseEntity<Void> logout(HttpServletRequest httpRequest) {
        authService.logout(refreshTokenCookies.read(httpRequest).orElse(null));
        return ResponseEntity.noContent()
                .header(HttpHeaders.SET_COOKIE, refreshTokenCookies.clear().toString())
                .build();
    }

    private ResponseEntity<AuthResponse> withRefreshCookie(ResponseEntity.BodyBuilder builder, AuthResult result) {
        return builder
                .header(HttpHeaders.SET_COOKIE, refreshTokenCookies.create(result.refreshToken()).toString())
                .body(result.body());
    }
}
