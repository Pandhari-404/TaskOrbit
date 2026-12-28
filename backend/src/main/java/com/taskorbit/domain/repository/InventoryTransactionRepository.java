package com.taskorbit.domain.repository;

import com.taskorbit.domain.entity.InventoryTransaction;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.UUID;

public interface InventoryTransactionRepository extends JpaRepository<InventoryTransaction, UUID> {
    List<InventoryTransaction> findByCompanyIdAndItemIdOrderByCreatedAtDesc(UUID companyId, UUID itemId);
    List<InventoryTransaction> findTop50ByCompanyIdOrderByCreatedAtDesc(UUID companyId);
}
