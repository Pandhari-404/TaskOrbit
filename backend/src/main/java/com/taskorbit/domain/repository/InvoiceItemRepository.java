package com.taskorbit.domain.repository;

import com.taskorbit.domain.entity.InvoiceItem;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.UUID;

public interface InvoiceItemRepository extends JpaRepository<InvoiceItem, UUID> {
    List<InvoiceItem> findByCompanyIdAndInvoiceId(UUID companyId, UUID invoiceId);
    void deleteByCompanyIdAndInvoiceId(UUID companyId, UUID invoiceId);
}
