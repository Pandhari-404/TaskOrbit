package com.taskorbit.domain.repository;

import com.taskorbit.domain.entity.Job;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.LocalDate;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface JobRepository extends JpaRepository<Job, UUID> {
    Optional<Job> findByIdAndCompanyIdAndDeletedAtIsNull(UUID id, UUID companyId);
    List<Job> findByCompanyIdAndDeletedAtIsNull(UUID companyId);
    List<Job> findByCompanyIdAndTechnicianIdAndDeletedAtIsNullOrderByScheduledDateAscScheduledTimeAsc(UUID companyId, UUID technicianId);
    List<Job> findByCompanyIdAndCustomerIdAndDeletedAtIsNullOrderByCreatedAtDesc(UUID companyId, UUID customerId);
    List<Job> findByCompanyIdAndScheduledDateBetweenAndDeletedAtIsNull(UUID companyId, LocalDate start, LocalDate end);
    List<Job> findByCompanyIdAndScheduledDateAndDeletedAtIsNull(UUID companyId, LocalDate date);
    List<Job> findTop10ByCompanyIdAndDeletedAtIsNullOrderByCreatedAtDesc(UUID companyId);
    long countByCompanyIdAndDeletedAtIsNull(UUID companyId);
    long countByCompanyIdAndStatusAndDeletedAtIsNull(UUID companyId, String status);
    long countByCompanyIdAndScheduledDateAndDeletedAtIsNull(UUID companyId, LocalDate date);
    long countByCompanyIdAndScheduledDateBetweenAndDeletedAtIsNull(UUID companyId, LocalDate start, LocalDate end);
    long countByCompanyIdAndTechnicianIdAndStatusAndDeletedAtIsNull(UUID companyId, UUID techId, String status);
    long countByCompanyIdAndTechnicianIdAndScheduledDateAndStatusNotInAndDeletedAtIsNull(
            UUID companyId, UUID techId, LocalDate date, List<String> excludedStatuses);
    List<Job> findByCompanyIdAndTechnicianIdAndScheduledDateAndStatusNotInAndDeletedAtIsNull(
            UUID companyId, UUID techId, LocalDate date, List<String> excludedStatuses);

    @Query("""
            SELECT j FROM Job j
            WHERE j.companyId = :companyId AND j.deletedAt IS NULL
              AND (:status IS NULL OR j.status = :status)
              AND (:priority IS NULL OR j.priority = :priority)
              AND (:techId IS NULL OR j.technicianId = :techId)
              AND (:customerId IS NULL OR j.customerId = :customerId)
              AND (:date IS NULL OR j.scheduledDate = :date)
              AND (:unassignedOnly = false OR j.technicianId IS NULL)
              AND (:q IS NULL OR LOWER(j.jobCode) LIKE LOWER(CONCAT('%', :q, '%'))
                   OR LOWER(j.serviceAddress) LIKE LOWER(CONCAT('%', :q, '%'))
                   OR j.pinCode LIKE CONCAT('%', :q, '%')
                   OR LOWER(j.city) LIKE LOWER(CONCAT('%', :q, '%')))
            """)
    Page<Job> search(
            @Param("companyId") UUID companyId,
            @Param("status") String status,
            @Param("priority") String priority,
            @Param("techId") UUID techId,
            @Param("customerId") UUID customerId,
            @Param("date") LocalDate date,
            @Param("unassignedOnly") boolean unassignedOnly,
            @Param("q") String q,
            Pageable pageable
    );
}
