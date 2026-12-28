package com.taskorbit.domain.repository;

import com.taskorbit.domain.entity.Notification;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface NotificationRepository extends JpaRepository<Notification, UUID> {
    List<Notification> findTop50ByUserIdOrderByCreatedAtDesc(UUID userId);
    List<Notification> findTop50ByCompanyIdOrderByCreatedAtDesc(UUID companyId);
    Optional<Notification> findByIdAndUserId(UUID id, UUID userId);
    long countByUserIdAndReadFlagFalse(UUID userId);
}
