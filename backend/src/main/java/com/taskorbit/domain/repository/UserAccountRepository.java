package com.taskorbit.domain.repository;

import com.taskorbit.domain.entity.UserAccount;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface UserAccountRepository extends JpaRepository<UserAccount, UUID> {
    Optional<UserAccount> findByEmailIgnoreCaseAndDeletedAtIsNull(String email);
    boolean existsByEmailIgnoreCase(String email);
    Optional<UserAccount> findByIdAndCompanyIdAndDeletedAtIsNull(UUID id, UUID companyId);
    List<UserAccount> findByCompanyIdAndDeletedAtIsNull(UUID companyId);
    Page<UserAccount> findByCompanyIdAndDeletedAtIsNull(UUID companyId, Pageable pageable);
    long countByCompanyIdAndDeletedAtIsNull(UUID companyId);
    long countByDeletedAtIsNull();
}
