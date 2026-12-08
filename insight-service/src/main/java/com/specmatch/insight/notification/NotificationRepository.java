package com.specmatch.insight.notification;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.Instant;
import java.util.Optional;

public interface NotificationRepository extends JpaRepository<Notification, Long> {

    Page<Notification> findByRecipientUserIdAndOrganizationId(Long recipientUserId, Long organizationId, Pageable pageable);

    Page<Notification> findByRecipientUserIdAndOrganizationIdAndReadAtIsNull(Long recipientUserId, Long organizationId, Pageable pageable);

    long countByRecipientUserIdAndOrganizationIdAndReadAtIsNull(Long recipientUserId, Long organizationId);

    /** Ownership check built into the query: another user's notification is "not found". */
    Optional<Notification> findByIdAndRecipientUserIdAndOrganizationId(Long id, Long recipientUserId, Long organizationId);

    @Modifying
    @Query("""
            update Notification n set n.readAt = :now
            where n.recipientUserId = :userId and n.organizationId = :organizationId and n.readAt is null
            """)
    int markAllRead(@Param("userId") Long userId, @Param("organizationId") Long organizationId, @Param("now") Instant now);
}
