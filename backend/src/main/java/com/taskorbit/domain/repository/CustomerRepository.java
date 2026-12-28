package com.taskorbit.domain.repository;

import com.taskorbit.domain.entity.Customer;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface CustomerRepository extends JpaRepository<Customer, UUID> {
    Optional<Customer> findByIdAndCompanyIdAndDeletedAtIsNull(UUID id, UUID companyId);
    Optional<Customer> findByUserIdAndCompanyIdAndDeletedAtIsNull(UUID userId, UUID companyId);
    List<Customer> findByCompanyIdAndDeletedAtIsNull(UUID companyId);
    long countByCompanyIdAndDeletedAtIsNull(UUID companyId);

    @Query("""
            SELECT c FROM Customer c
            WHERE c.companyId = :companyId AND c.deletedAt IS NULL
              AND (:active IS NULL OR c.active = :active)
              AND (:type IS NULL OR c.customerType = :type)
              AND (:q IS NULL OR LOWER(c.fullName) LIKE LOWER(CONCAT('%', :q, '%'))
                   OR LOWER(COALESCE(c.email,'')) LIKE LOWER(CONCAT('%', :q, '%'))
                   OR c.phone LIKE CONCAT('%', :q, '%')
                   OR c.pinCode LIKE CONCAT('%', :q, '%')
                   OR LOWER(c.city) LIKE LOWER(CONCAT('%', :q, '%')))
            """)
    Page<Customer> search(
            @Param("companyId") UUID companyId,
            @Param("q") String q,
            @Param("type") String type,
            @Param("active") Boolean active,
            Pageable pageable
    );
}
