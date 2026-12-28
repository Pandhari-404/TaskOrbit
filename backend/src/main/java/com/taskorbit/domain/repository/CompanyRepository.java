package com.taskorbit.domain.repository;

import com.taskorbit.domain.entity.Company;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.Optional;
import java.util.UUID;

public interface CompanyRepository extends JpaRepository<Company, UUID> {
    Optional<Company> findBySlug(String slug);
    boolean existsBySlug(String slug);
    boolean existsByEmailIgnoreCase(String email);
    Page<Company> findByDeletedAtIsNull(Pageable pageable);
    Page<Company> findByDeletedAtIsNullAndStatus(String status, Pageable pageable);
    long countByDeletedAtIsNull();
    long countByDeletedAtIsNullAndStatus(String status);
}
