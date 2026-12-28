package com.taskorbit.domain.repository;

import com.taskorbit.domain.entity.Subscription;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface SubscriptionRepository extends JpaRepository<Subscription, UUID> {
    Optional<Subscription> findFirstByCompanyIdOrderByCreatedAtDesc(UUID companyId);
    List<Subscription> findByCompanyIdOrderByCreatedAtDesc(UUID companyId);
    long countByStatus(String status);
}
