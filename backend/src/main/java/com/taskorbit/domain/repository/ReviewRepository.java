package com.taskorbit.domain.repository;

import com.taskorbit.domain.entity.Review;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface ReviewRepository extends JpaRepository<Review, UUID> {
    Optional<Review> findByIdAndCompanyId(UUID id, UUID companyId);
    Optional<Review> findByJobId(UUID jobId);
    List<Review> findByCompanyIdOrderByCreatedAtDesc(UUID companyId);
    List<Review> findByCompanyIdAndCustomerIdOrderByCreatedAtDesc(UUID companyId, UUID customerId);
    List<Review> findByCompanyIdAndTechnicianIdOrderByCreatedAtDesc(UUID companyId, UUID technicianId);
}
