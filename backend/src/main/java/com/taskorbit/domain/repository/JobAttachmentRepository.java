package com.taskorbit.domain.repository;

import com.taskorbit.domain.entity.JobAttachment;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.UUID;

public interface JobAttachmentRepository extends JpaRepository<JobAttachment, UUID> {
    List<JobAttachment> findByCompanyIdAndJobIdOrderByCreatedAtDesc(UUID companyId, UUID jobId);
}
