package com.taskorbit.domain.repository;

import com.taskorbit.domain.entity.JobStatusHistory;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.UUID;

public interface JobStatusHistoryRepository extends JpaRepository<JobStatusHistory, UUID> {
    List<JobStatusHistory> findByCompanyIdAndJobIdOrderByCreatedAtAsc(UUID companyId, UUID jobId);
    List<JobStatusHistory> findTop15ByCompanyIdOrderByCreatedAtDesc(UUID companyId);
}
