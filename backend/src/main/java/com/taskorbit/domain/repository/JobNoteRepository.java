package com.taskorbit.domain.repository;

import com.taskorbit.domain.entity.JobNote;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.UUID;

public interface JobNoteRepository extends JpaRepository<JobNote, UUID> {
    List<JobNote> findByCompanyIdAndJobIdOrderByCreatedAtDesc(UUID companyId, UUID jobId);
}
