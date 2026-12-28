package com.taskorbit.domain.repository;

import com.taskorbit.domain.entity.SubscriptionPayment;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.UUID;

public interface SubscriptionPaymentRepository extends JpaRepository<SubscriptionPayment, UUID> {
    List<SubscriptionPayment> findByCompanyIdOrderByCreatedAtDesc(UUID companyId);
    List<SubscriptionPayment> findAllByOrderByCreatedAtDesc();
}
