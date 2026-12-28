package com.taskorbit.domain.repository;

import com.taskorbit.domain.entity.Invoice;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface InvoiceRepository extends JpaRepository<Invoice, UUID> {
    Optional<Invoice> findByIdAndCompanyId(UUID id, UUID companyId);
    List<Invoice> findByCompanyIdOrderByCreatedAtDesc(UUID companyId);
    List<Invoice> findByCompanyIdAndCustomerIdOrderByCreatedAtDesc(UUID companyId, UUID customerId);
    List<Invoice> findByCompanyIdAndJobId(UUID companyId, UUID jobId);

    @Query("""
            SELECT i FROM Invoice i
            WHERE i.companyId = :companyId
              AND (:status IS NULL OR i.status = :status)
              AND (:customerId IS NULL OR i.customerId = :customerId)
              AND (:q IS NULL OR LOWER(i.invoiceNumber) LIKE LOWER(CONCAT('%', :q, '%'))
                   OR LOWER(i.customerNameSnapshot) LIKE LOWER(CONCAT('%', :q, '%')))
            """)
    Page<Invoice> search(
            @Param("companyId") UUID companyId,
            @Param("status") String status,
            @Param("customerId") UUID customerId,
            @Param("q") String q,
            Pageable pageable
    );
}
