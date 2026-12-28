package com.taskorbit.domain.repository;

import com.taskorbit.domain.entity.InventoryItem;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface InventoryItemRepository extends JpaRepository<InventoryItem, UUID> {
    List<InventoryItem> findByCompanyIdAndDeletedAtIsNullOrderByNameAsc(UUID companyId);
    Optional<InventoryItem> findByIdAndCompanyIdAndDeletedAtIsNull(UUID id, UUID companyId);
    boolean existsByCompanyIdAndSkuIgnoreCaseAndDeletedAtIsNull(UUID companyId, String sku);

    @Query("SELECT i FROM InventoryItem i WHERE i.companyId = :companyId AND i.deletedAt IS NULL AND i.active = true AND i.availableQuantity <= i.minStockLevel")
    List<InventoryItem> findLowStock(@Param("companyId") UUID companyId);
}
