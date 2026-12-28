package com.taskorbit.domain.repository;

import com.taskorbit.domain.entity.Technician;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface TechnicianRepository extends JpaRepository<Technician, UUID> {
    Optional<Technician> findByIdAndCompanyIdAndDeletedAtIsNull(UUID id, UUID companyId);
    Optional<Technician> findByUserIdAndCompanyIdAndDeletedAtIsNull(UUID userId, UUID companyId);
    List<Technician> findByCompanyIdAndDeletedAtIsNull(UUID companyId);
    List<Technician> findByCompanyIdAndActiveTrueAndDeletedAtIsNull(UUID companyId);
    long countByCompanyIdAndDeletedAtIsNull(UUID companyId);
    long countByCompanyIdAndActiveTrueAndDeletedAtIsNull(UUID companyId);

    @Query("""
            SELECT t FROM Technician t
            WHERE t.companyId = :companyId AND t.deletedAt IS NULL
              AND (:availability IS NULL OR t.availabilityStatus = :availability)
              AND (:q IS NULL OR LOWER(t.fullName) LIKE LOWER(CONCAT('%', :q, '%'))
                   OR t.phone LIKE CONCAT('%', :q, '%')
                   OR LOWER(COALESCE(t.workingArea,'')) LIKE LOWER(CONCAT('%', :q, '%'))
                   OR LOWER(COALESCE(t.pinCodesServed,'')) LIKE LOWER(CONCAT('%', :q, '%')))
            """)
    Page<Technician> search(
            @Param("companyId") UUID companyId,
            @Param("q") String q,
            @Param("availability") String availability,
            Pageable pageable
    );
}
