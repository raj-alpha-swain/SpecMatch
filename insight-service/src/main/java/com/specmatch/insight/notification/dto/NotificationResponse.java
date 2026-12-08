package com.specmatch.insight.notification.dto;

import com.specmatch.insight.notification.NotificationType;

import java.time.Instant;

public record NotificationResponse(
        Long id,
        NotificationType type,
        String title,
        String message,
        String subjectType,
        Long subjectId,
        boolean read,
        Instant createdAt) {
}
