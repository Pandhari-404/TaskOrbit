package com.taskorbit.domain.repository;

import com.taskorbit.domain.entity.ServiceItem;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface ServiceItemRepository extends JpaRepository<ServiceItem, UUID> {
    List<ServiceItem> findByCompanyIdAndDeletedAtIsNullOrderByNameAsc(UUID companyId);
    List<ServiceItem> findByCompanyIdAndAvailableTrueAndDeletedAtIsNullOrderByNameAsc(UUID companyId);
    Optional<ServiceItem> findByIdAndCompanyIdAndDeletedAtIsNull(UUID id, UUID companyId);
}
