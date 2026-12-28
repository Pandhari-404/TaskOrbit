package com.taskorbit.modules.inventory;

import com.taskorbit.common.ApiException;
import com.taskorbit.common.ApiResponse;
import com.taskorbit.common.MoneyUtil;
import com.taskorbit.domain.entity.InventoryItem;
import com.taskorbit.domain.entity.InventoryTransaction;
import com.taskorbit.domain.entity.Supplier;
import com.taskorbit.domain.repository.InventoryItemRepository;
import com.taskorbit.domain.repository.InventoryTransactionRepository;
import com.taskorbit.domain.repository.SupplierRepository;
import com.taskorbit.modules.audit.AuditService;
import com.taskorbit.security.TenantContext;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.*;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import java.util.Set;
import java.util.UUID;

@Service
public class InventoryService {

    private final InventoryItemRepository itemRepository;
    private final InventoryTransactionRepository txRepository;
    private final SupplierRepository supplierRepository;
    private final AuditService auditService;

    public InventoryService(
            InventoryItemRepository itemRepository,
            InventoryTransactionRepository txRepository,
            SupplierRepository supplierRepository,
            AuditService auditService
    ) {
        this.itemRepository = itemRepository;
        this.txRepository = txRepository;
        this.supplierRepository = supplierRepository;
        this.auditService = auditService;
    }

    public List<ItemDto> listItems() {
        return itemRepository.findByCompanyIdAndDeletedAtIsNullOrderByNameAsc(TenantContext.requireCompanyId())
                .stream().map(this::toDto).toList();
    }

    public List<ItemDto> lowStockItems() {
        return itemRepository.findLowStock(TenantContext.requireCompanyId()).stream().map(this::toDto).toList();
    }

    @Transactional
    public ItemDto createItem(ItemRequest req) {
        UUID companyId = TenantContext.requireCompanyId();
        if (itemRepository.existsByCompanyIdAndSkuIgnoreCaseAndDeletedAtIsNull(companyId, req.sku().trim())) {
            throw ApiException.conflict("An inventory item with SKU '" + req.sku() + "' already exists.");
        }
        InventoryItem i = new InventoryItem();
        i.setCompanyId(companyId);
        applyItem(i, req, companyId);
        i = itemRepository.save(i);
        if (i.getAvailableQuantity().compareTo(BigDecimal.ZERO) > 0) {
            recordTransaction(companyId, i.getId(), null, "PURCHASE", i.getAvailableQuantity(),
                    i.getAvailableQuantity(), i.getPurchasePrice(), "Opening stock");
        }
        auditService.log(companyId, "INVENTORY_CREATED", "INVENTORY", i.getId().toString(), "Added SKU " + i.getSku());
        return toDto(i);
    }

    @Transactional
    public ItemDto updateItem(UUID id, ItemRequest req) {
        UUID companyId = TenantContext.requireCompanyId();
        InventoryItem i = itemRepository.findByIdAndCompanyIdAndDeletedAtIsNull(id, companyId)
                .orElseThrow(() -> ApiException.notFound("Inventory item not found."));
        BigDecimal existingQty = i.getAvailableQuantity();
        applyItem(i, req, companyId);
        i.setAvailableQuantity(existingQty); // Quantity changes must go through controlled stock adjustment
        return toDto(itemRepository.save(i));
    }

    @Transactional
    public ItemDto adjustStock(UUID itemId, StockAdjustRequest req) {
        UUID companyId = TenantContext.requireCompanyId();
        String type = req.transactionType().toUpperCase();
        if (!Set.of("PURCHASE", "JOB_USAGE", "ADJUSTMENT", "RETURN").contains(type)) {
            throw ApiException.badRequest("Invalid stock transaction type.");
        }
        return adjustStockInternal(companyId, itemId, null, type, req.quantityDelta(), req.unitCost(), req.referenceNote());
    }

    @Transactional
    public ItemDto adjustStockInternal(UUID companyId, UUID itemId, UUID jobId, String type,
                                       BigDecimal delta, BigDecimal unitCost, String note) {
        InventoryItem i = itemRepository.findByIdAndCompanyIdAndDeletedAtIsNull(itemId, companyId)
                .orElseThrow(() -> ApiException.notFound("Inventory item not found."));
        BigDecimal newBalance = i.getAvailableQuantity().add(delta);
        if (newBalance.compareTo(BigDecimal.ZERO) < 0) {
            throw ApiException.badRequest("Insufficient stock for " + i.getName() + ". Available: " + i.getAvailableQuantity());
        }
        i.setAvailableQuantity(MoneyUtil.round(newBalance));
        i = itemRepository.save(i);
        recordTransaction(companyId, itemId, jobId, type, MoneyUtil.round(delta),
                i.getAvailableQuantity(), unitCost != null ? unitCost : i.getPurchasePrice(), note);
        return toDto(i);
    }

    @Transactional
    public void deactivateItem(UUID id) {
        InventoryItem i = itemRepository.findByIdAndCompanyIdAndDeletedAtIsNull(id, TenantContext.requireCompanyId())
                .orElseThrow(() -> ApiException.notFound("Inventory item not found."));
        i.setActive(false);
        i.setDeletedAt(Instant.now());
        itemRepository.save(i);
    }

    public List<TxDto> recentTransactions(UUID itemId) {
        UUID companyId = TenantContext.requireCompanyId();
        var list = (itemId != null)
                ? txRepository.findByCompanyIdAndItemIdOrderByCreatedAtDesc(companyId, itemId)
                : txRepository.findTop50ByCompanyIdOrderByCreatedAtDesc(companyId);
        return list.stream().map(t -> {
            String itemName = itemRepository.findById(t.getItemId()).map(InventoryItem::getName).orElse("Item");
            return new TxDto(t.getId(), t.getItemId(), itemName, t.getJobId(), t.getTransactionType(),
                    t.getQuantityDelta(), t.getBalanceAfter(), t.getUnitCost(), t.getReferenceNote(), t.getCreatedAt());
        }).toList();
    }

    public List<SupplierDto> listSuppliers() {
        return supplierRepository.findByCompanyIdOrderByNameAsc(TenantContext.requireCompanyId())
                .stream().map(SupplierDto::from).toList();
    }

    @Transactional
    public SupplierDto createSupplier(SupplierRequest req) {
        UUID companyId = TenantContext.requireCompanyId();
        Supplier s = new Supplier();
        s.setCompanyId(companyId);
        s.setName(req.name().trim());
        s.setContactPerson(req.contactPerson());
        s.setPhone(req.phone());
        s.setEmail(req.email());
        s.setGstin(req.gstin());
        s.setAddress(req.address());
        return SupplierDto.from(supplierRepository.save(s));
    }

    private void recordTransaction(UUID companyId, UUID itemId, UUID jobId, String type,
                                   BigDecimal delta, BigDecimal balanceAfter, BigDecimal unitCost, String note) {
        InventoryTransaction tx = new InventoryTransaction();
        tx.setCompanyId(companyId);
        tx.setItemId(itemId);
        tx.setJobId(jobId);
        tx.setTransactionType(type);
        tx.setQuantityDelta(delta);
        tx.setBalanceAfter(balanceAfter);
        tx.setUnitCost(unitCost != null ? unitCost : BigDecimal.ZERO);
        tx.setReferenceNote(note);
        tx.setPerformedById(TenantContext.currentUserOrNull() != null ? TenantContext.currentUserOrNull().userId() : null);
        txRepository.save(tx);
    }

    private void applyItem(InventoryItem i, ItemRequest req, UUID companyId) {
        if (req.supplierId() != null) {
            supplierRepository.findByIdAndCompanyId(req.supplierId(), companyId)
                    .orElseThrow(() -> ApiException.notFound("Supplier not found."));
        }
        i.setSupplierId(req.supplierId());
        i.setName(req.name().trim());
        i.setSku(req.sku().trim().toUpperCase());
        i.setCategory(req.category().trim());
        i.setUnit(req.unit() != null ? req.unit().toUpperCase() : "PCS");
        i.setAvailableQuantity(req.availableQuantity() != null ? req.availableQuantity() : BigDecimal.ZERO);
        i.setMinStockLevel(req.minStockLevel() != null ? req.minStockLevel() : new BigDecimal("5.00"));
        i.setPurchasePrice(req.purchasePrice() != null ? req.purchasePrice() : BigDecimal.ZERO);
        i.setSellingPrice(req.sellingPrice() != null ? req.sellingPrice() : BigDecimal.ZERO);
        i.setGstRate(req.gstRate() != null ? req.gstRate() : new BigDecimal("18.00"));
        i.setActive(req.active() == null || req.active());
    }

    private ItemDto toDto(InventoryItem i) {
        String supplierName = i.getSupplierId() != null
                ? supplierRepository.findById(i.getSupplierId()).map(Supplier::getName).orElse(null)
                : null;
        boolean lowStock = i.getAvailableQuantity().compareTo(i.getMinStockLevel()) <= 0;
        return new ItemDto(i.getId(), i.getSupplierId(), supplierName, i.getName(), i.getSku(),
                i.getCategory(), i.getUnit(), i.getAvailableQuantity(), i.getMinStockLevel(),
                i.getPurchasePrice(), i.getSellingPrice(), i.getGstRate(), lowStock, i.isActive());
    }

    public record ItemRequest(
            UUID supplierId, @NotBlank String name, @NotBlank String sku, @NotBlank String category,
            String unit, BigDecimal availableQuantity, BigDecimal minStockLevel,
            BigDecimal purchasePrice, BigDecimal sellingPrice, BigDecimal gstRate, Boolean active
    ) {}

    public record ItemDto(
            UUID id, UUID supplierId, String supplierName, String name, String sku, String category,
            String unit, BigDecimal availableQuantity, BigDecimal minStockLevel,
            BigDecimal purchasePrice, BigDecimal sellingPrice, BigDecimal gstRate, boolean lowStock, boolean active
    ) {}

    public record StockAdjustRequest(
            @NotBlank String transactionType, @NotNull BigDecimal quantityDelta,
            BigDecimal unitCost, String referenceNote
    ) {}

    public record TxDto(
            UUID id, UUID itemId, String itemName, UUID jobId, String transactionType,
            BigDecimal quantityDelta, BigDecimal balanceAfter, BigDecimal unitCost,
            String referenceNote, Instant createdAt
    ) {}

    public record SupplierRequest(@NotBlank String name, String contactPerson, String phone, String email, String gstin, String address) {}
    public record SupplierDto(UUID id, String name, String contactPerson, String phone, String email, String gstin, String address, boolean active) {
        static SupplierDto from(Supplier s) {
            return new SupplierDto(s.getId(), s.getName(), s.getContactPerson(), s.getPhone(), s.getEmail(), s.getGstin(), s.getAddress(), s.isActive());
        }
    }

    @RestController
    @RequestMapping("/api/inventory")
    @Tag(name = "Inventory")
    public static class InventoryController {
        private final InventoryService service;

        public InventoryController(InventoryService service) {
            this.service = service;
        }

        @GetMapping("/items")
        public ApiResponse<List<ItemDto>> list() {
            return ApiResponse.ok(service.listItems());
        }

        @GetMapping("/low-stock")
        public ApiResponse<List<ItemDto>> lowStock() {
            return ApiResponse.ok(service.lowStockItems());
        }

        @PostMapping("/items")
        @PreAuthorize("hasAnyRole('COMPANY_OWNER','ADMIN')")
        public ApiResponse<ItemDto> create(@Valid @RequestBody ItemRequest req) {
            return ApiResponse.ok("Inventory item created.", service.createItem(req));
        }

        @PutMapping("/items/{id}")
        @PreAuthorize("hasAnyRole('COMPANY_OWNER','ADMIN')")
        public ApiResponse<ItemDto> update(@PathVariable UUID id, @Valid @RequestBody ItemRequest req) {
            return ApiResponse.ok("Inventory item updated.", service.updateItem(id, req));
        }

        @PostMapping("/items/{id}/adjust")
        @PreAuthorize("hasAnyRole('COMPANY_OWNER','ADMIN','DISPATCHER')")
        public ApiResponse<ItemDto> adjust(@PathVariable UUID id, @Valid @RequestBody StockAdjustRequest req) {
            return ApiResponse.ok("Stock updated.", service.adjustStock(id, req));
        }

        @DeleteMapping("/items/{id}")
        @PreAuthorize("hasAnyRole('COMPANY_OWNER','ADMIN')")
        public ApiResponse<Void> delete(@PathVariable UUID id) {
            service.deactivateItem(id);
            return ApiResponse.message("Inventory item deactivated.");
        }

        @GetMapping("/transactions")
        public ApiResponse<List<TxDto>> transactions(@RequestParam(required = false) UUID itemId) {
            return ApiResponse.ok(service.recentTransactions(itemId));
        }

        @GetMapping("/suppliers")
        public ApiResponse<List<SupplierDto>> suppliers() {
            return ApiResponse.ok(service.listSuppliers());
        }

        @PostMapping("/suppliers")
        @PreAuthorize("hasAnyRole('COMPANY_OWNER','ADMIN')")
        public ApiResponse<SupplierDto> createSupplier(@Valid @RequestBody SupplierRequest req) {
            return ApiResponse.ok("Supplier added.", service.createSupplier(req));
        }
    }
}
