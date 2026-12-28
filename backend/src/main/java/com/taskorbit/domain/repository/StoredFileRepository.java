package com.taskorbit.domain.repository;

import com.taskorbit.domain.entity.StoredFile;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.Optional;
import java.util.UUID;

public interface StoredFileRepository extends JpaRepository<StoredFile, UUID> {
    Optional<StoredFile> findByIdAndCompanyId(UUID id, UUID companyId);
}
