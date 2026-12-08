package com.specmatch.insight.notification;

import com.specmatch.insight.common.PageResponse;
import com.specmatch.insight.config.OpenApiConfig;
import com.specmatch.insight.notification.dto.MarkAllReadResponse;
import com.specmatch.insight.notification.dto.NotificationResponse;
import com.specmatch.insight.notification.dto.UnreadCountResponse;
import com.specmatch.insight.security.AuthenticatedUser;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/notifications")
@Tag(name = "Notifications", description = "In-app notifications for the authenticated user")
@SecurityRequirement(name = OpenApiConfig.BEARER_SCHEME)
public class NotificationController {

    private final NotificationService notificationService;

    public NotificationController(NotificationService notificationService) {
        this.notificationService = notificationService;
    }

    @GetMapping
    @Operation(summary = "My notifications, newest first")
    public PageResponse<NotificationResponse> list(@AuthenticationPrincipal Jwt jwt,
                                                   @RequestParam(name = "unreadOnly", defaultValue = "false") boolean unreadOnly,
                                                   @RequestParam(name = "page", defaultValue = "0") int page,
                                                   @RequestParam(name = "size", defaultValue = "10") int size) {
        return notificationService.listForUser(AuthenticatedUser.from(jwt), unreadOnly, page, size);
    }

    @GetMapping("/unread-count")
    @Operation(summary = "Number of unread notifications (drives the bell badge)")
    public UnreadCountResponse unreadCount(@AuthenticationPrincipal Jwt jwt) {
        return new UnreadCountResponse(notificationService.countUnread(AuthenticatedUser.from(jwt)));
    }

    @PatchMapping("/{notificationId}/read")
    @Operation(summary = "Mark one notification as read")
    public ResponseEntity<Void> markRead(@AuthenticationPrincipal Jwt jwt, @PathVariable("notificationId") Long notificationId) {
        notificationService.markRead(AuthenticatedUser.from(jwt), notificationId);
        return ResponseEntity.noContent().build();
    }

    @PostMapping("/read-all")
    @Operation(summary = "Mark all my notifications as read")
    public MarkAllReadResponse markAllRead(@AuthenticationPrincipal Jwt jwt) {
        return new MarkAllReadResponse(notificationService.markAllRead(AuthenticatedUser.from(jwt)));
    }
}
