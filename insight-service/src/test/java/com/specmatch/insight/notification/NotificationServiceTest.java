package com.specmatch.insight.notification;

import com.specmatch.insight.common.NotFoundException;
import com.specmatch.insight.security.AuthenticatedUser;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class NotificationServiceTest {

    private static final Instant NOW = Instant.parse("2026-12-01T10:00:00Z");
    private static final AuthenticatedUser RAJ = new AuthenticatedUser(42L, 7L, "ANALYST");

    @Mock
    private NotificationRepository repository;

    private NotificationService service;

    @BeforeEach
    void setUp() {
        service = new NotificationService(repository, Clock.fixed(NOW, ZoneOffset.UTC));
    }

    @Test
    void markReadSetsTimestampOnOwnNotification() {
        Notification notification = new Notification(7L, 42L, NotificationType.BULK_JOB_COMPLETED,
                "Tender TND-2026-114 processed", "48 of 50 line items matched to Indian Standards", "BULK_JOB", 12L);
        when(repository.findByIdAndRecipientUserIdAndOrganizationId(5L, 42L, 7L)).thenReturn(Optional.of(notification));

        service.markRead(RAJ, 5L);

        assertThat(notification.getReadAt()).isEqualTo(NOW);
    }

    @Test
    void someoneElsesNotificationIsNotFound() {
        when(repository.findByIdAndRecipientUserIdAndOrganizationId(99L, 42L, 7L)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> service.markRead(RAJ, 99L)).isInstanceOf(NotFoundException.class);
    }

    @Test
    void responseFlagsReadState() {
        Notification notification = new Notification(7L, 42L, NotificationType.SYSTEM, "Welcome", "Hello", null, null);
        assertThat(NotificationService.toResponse(notification).read()).isFalse();

        notification.markRead(NOW);
        assertThat(NotificationService.toResponse(notification).read()).isTrue();
    }
}
