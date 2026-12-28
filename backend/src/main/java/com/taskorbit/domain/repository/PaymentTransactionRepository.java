package com.taskorbit.domain.repository;

import com.taskorbit.domain.entity.PaymentTransaction;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.UUID;

public interface PaymentTransactionRepository extends JpaRepository<PaymentTransaction, UUID> {
    List<PaymentTransaction> findByCompanyIdAndPaymentIdOrderByCreatedAtDesc(UUID companyId, UUID paymentId);
}
