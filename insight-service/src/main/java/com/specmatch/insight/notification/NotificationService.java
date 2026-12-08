package com.specmatch.insight.notification;

import com.specmatch.insight.common.NotFoundException;
import com.specmatch.insight.common.PageResponse;
import com.specmatch.insight.notification.dto.NotificationResponse;
import com.specmatch.insight.security.AuthenticatedUser;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;
import java.util.ArrayList;
import java.util.List;

@Service
public class NotificationService {

    private static final int MAX_PAGE_SIZE = 50;

    private final NotificationRepository repository;
    private final Clock clock;

    public NotificationService(NotificationRepository repository, Clock clock) {
        this.repository = repository;
        this.clock = clock;
    }

    @Transactional(readOnly = true)
    public PageResponse<NotificationResponse> listForUser(AuthenticatedUser user, boolean unreadOnly, int page, int size) {
        Pageable pageable = PageRequest.of(Math.max(page, 0), Math.min(Math.max(size, 1), MAX_PAGE_SIZE),
                Sort.by(Sort.Direction.DESC, "createdAt"));
        Page<Notification> result = unreadOnly
                ? repository.findByRecipientUserIdAndOrganizationIdAndReadAtIsNull(user.userId(), user.organizationId(), pageable)
                : repository.findByRecipientUserIdAndOrganizationId(user.userId(), user.organizationId(), pageable);

        List<NotificationResponse> content = new ArrayList<>();
        for (Notification notification : result.getContent()) {
            content.add(toResponse(notification));
        }
        return new PageResponse<>(content, result.getNumber(), result.getSize(), result.getTotalElements(),
                result.getTotalPages(), result.isFirst(), result.isLast());
    }

    @Transactional(readOnly = true)
    public long countUnread(AuthenticatedUser user) {
        return repository.countByRecipientUserIdAndOrganizationIdAndReadAtIsNull(user.userId(), user.organizationId());
    }

    @Transactional
    public void markRead(AuthenticatedUser user, Long notificationId) {
        Notification notification = repository
                .findByIdAndRecipientUserIdAndOrganizationId(notificationId, user.userId(), user.organizationId())
                .orElseThrow(() -> new NotFoundException("Notification", notificationId));
        notification.markRead(clock.instant());
    }

    @Transactional
    public int markAllRead(AuthenticatedUser user) {
        return repository.markAllRead(user.userId(), user.organizationId(), clock.instant());
    }

    static NotificationResponse toResponse(Notification notification) {
        return new NotificationResponse(
                notification.getId(),
                notification.getType(),
                notification.getTitle(),
                notification.getMessage(),
                notification.getSubjectType(),
                notification.getSubjectId(),
                notification.getReadAt() != null,
                notification.getCreatedAt());
    }
}
