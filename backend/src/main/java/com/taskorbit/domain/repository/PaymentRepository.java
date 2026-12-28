package com.taskorbit.domain.repository;

import com.taskorbit.domain.entity.Payment;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface PaymentRepository extends JpaRepository<Payment, UUID> {
    Optional<Payment> findByIdAndCompanyId(UUID id, UUID companyId);
    Optional<Payment> findByGatewayOrderId(String gatewayOrderId);
    Optional<Payment> findByIdempotencyKey(String idempotencyKey);
    List<Payment> findByCompanyIdAndInvoiceIdOrderByCreatedAtDesc(UUID companyId, UUID invoiceId);
    List<Payment> findByCompanyIdAndCustomerIdOrderByCreatedAtDesc(UUID companyId, UUID customerId);
    List<Payment> findByCompanyIdOrderByCreatedAtDesc(UUID companyId);
    Page<Payment> findByCompanyId(UUID companyId, Pageable pageable);
}
