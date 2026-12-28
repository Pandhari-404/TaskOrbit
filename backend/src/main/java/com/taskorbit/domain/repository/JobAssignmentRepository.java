package com.taskorbit.domain.repository;

import com.taskorbit.domain.entity.JobAssignment;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.UUID;

public interface JobAssignmentRepository extends JpaRepository<JobAssignment, UUID> {
    List<JobAssignment> findByCompanyIdAndJobIdOrderByAssignedAtDesc(UUID companyId, UUID jobId);
    List<JobAssignment> findByCompanyIdAndJobIdAndActiveTrue(UUID companyId, UUID jobId);
}
