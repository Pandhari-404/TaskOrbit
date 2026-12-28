package com.taskorbit.domain.repository;

import com.taskorbit.domain.entity.NotificationTemplate;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface NotificationTemplateRepository extends JpaRepository<NotificationTemplate, UUID> {
    List<NotificationTemplate> findByCompanyIdOrderByEventTypeAsc(UUID companyId);
    Optional<NotificationTemplate> findByCompanyIdAndEventTypeAndChannel(UUID companyId, String eventType, String channel);
    Optional<NotificationTemplate> findByIdAndCompanyId(UUID id, UUID companyId);
}
