package com.taskorbit.domain.repository;

import com.taskorbit.domain.entity.JobMaterial;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.UUID;

public interface JobMaterialRepository extends JpaRepository<JobMaterial, UUID> {
    List<JobMaterial> findByCompanyIdAndJobIdOrderByCreatedAtAsc(UUID companyId, UUID jobId);
}
