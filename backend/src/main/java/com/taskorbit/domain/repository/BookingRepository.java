package com.taskorbit.domain.repository;

import com.taskorbit.domain.entity.Booking;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.LocalDate;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface BookingRepository extends JpaRepository<Booking, UUID> {
    Optional<Booking> findByIdAndCompanyIdAndDeletedAtIsNull(UUID id, UUID companyId);
    List<Booking> findTop10ByCompanyIdAndDeletedAtIsNullOrderByCreatedAtDesc(UUID companyId);
    List<Booking> findByCompanyIdAndCustomerIdAndDeletedAtIsNullOrderByCreatedAtDesc(UUID companyId, UUID customerId);
    List<Booking> findByCompanyIdAndDeletedAtIsNull(UUID companyId);
    long countByCompanyIdAndDeletedAtIsNull(UUID companyId);
    long countByCompanyIdAndStatusAndDeletedAtIsNull(UUID companyId, String status);

    @Query("""
            SELECT b FROM Booking b
            WHERE b.companyId = :companyId AND b.deletedAt IS NULL
              AND (:status IS NULL OR b.status = :status)
              AND (:customerId IS NULL OR b.customerId = :customerId)
              AND (:date IS NULL OR b.scheduledDate = :date)
              AND (:q IS NULL OR LOWER(b.bookingRef) LIKE LOWER(CONCAT('%', :q, '%'))
                   OR LOWER(b.serviceAddress) LIKE LOWER(CONCAT('%', :q, '%'))
                   OR b.pinCode LIKE CONCAT('%', :q, '%'))
            """)
    Page<Booking> search(
            @Param("companyId") UUID companyId,
            @Param("status") String status,
            @Param("customerId") UUID customerId,
            @Param("date") LocalDate date,
            @Param("q") String q,
            Pageable pageable
    );
}
