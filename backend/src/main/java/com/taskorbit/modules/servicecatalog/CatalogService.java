package com.taskorbit.modules.servicecatalog;

import com.taskorbit.common.ApiException;
import com.taskorbit.common.ApiResponse;
import com.taskorbit.domain.entity.ServiceCategory;
import com.taskorbit.domain.entity.ServiceItem;
import com.taskorbit.domain.repository.ServiceCategoryRepository;
import com.taskorbit.domain.repository.ServiceItemRepository;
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
public class CatalogService {

    private final ServiceCategoryRepository categoryRepository;
    private final ServiceItemRepository serviceRepository;

    public CatalogService(ServiceCategoryRepository categoryRepository, ServiceItemRepository serviceRepository) {
        this.categoryRepository = categoryRepository;
        this.serviceRepository = serviceRepository;
    }

    public List<CategoryDto> listCategories() {
        return categoryRepository.findByCompanyIdOrderBySortOrderAscNameAsc(TenantContext.requireCompanyId())
                .stream().map(CategoryDto::from).toList();
    }

    @Transactional
    public CategoryDto createCategory(CategoryRequest req) {
        UUID companyId = TenantContext.requireCompanyId();
        if (categoryRepository.existsByCompanyIdAndNameIgnoreCase(companyId, req.name().trim())) {
            throw ApiException.conflict("Category with that name already exists.");
        }
        ServiceCategory cat = new ServiceCategory();
        cat.setCompanyId(companyId);
        cat.setName(req.name().trim());
        cat.setDescription(req.description());
        cat.setIcon(req.icon());
        cat.setActive(req.active() == null || req.active());
        cat.setSortOrder(req.sortOrder());
        return CategoryDto.from(categoryRepository.save(cat));
    }

    @Transactional
    public CategoryDto updateCategory(UUID id, CategoryRequest req) {
        ServiceCategory cat = categoryRepository.findByIdAndCompanyId(id, TenantContext.requireCompanyId())
                .orElseThrow(() -> ApiException.notFound("Category not found."));
        cat.setName(req.name().trim());
        cat.setDescription(req.description());
        cat.setIcon(req.icon());
        if (req.active() != null) cat.setActive(req.active());
        cat.setSortOrder(req.sortOrder());
        return CategoryDto.from(categoryRepository.save(cat));
    }

    public List<ServiceDto> listServices(boolean availableOnly) {
        UUID companyId = TenantContext.requireCompanyId();
        var items = availableOnly
                ? serviceRepository.findByCompanyIdAndAvailableTrueAndDeletedAtIsNullOrderByNameAsc(companyId)
                : serviceRepository.findByCompanyIdAndDeletedAtIsNullOrderByNameAsc(companyId);
        return items.stream().map(this::toDto).toList();
    }

    @Transactional
    public ServiceDto createService(ServiceRequest req) {
        UUID companyId = TenantContext.requireCompanyId();
        ServiceItem s = new ServiceItem();
        s.setCompanyId(companyId);
        apply(s, req, companyId);
        return toDto(serviceRepository.save(s));
    }

    @Transactional
    public ServiceDto updateService(UUID id, ServiceRequest req) {
        UUID companyId = TenantContext.requireCompanyId();
        ServiceItem s = serviceRepository.findByIdAndCompanyIdAndDeletedAtIsNull(id, companyId)
                .orElseThrow(() -> ApiException.notFound("Service not found."));
        apply(s, req, companyId);
        return toDto(serviceRepository.save(s));
    }

    @Transactional
    public void deleteService(UUID id) {
        ServiceItem s = serviceRepository.findByIdAndCompanyIdAndDeletedAtIsNull(id, TenantContext.requireCompanyId())
                .orElseThrow(() -> ApiException.notFound("Service not found."));
        s.setAvailable(false);
        s.setDeletedAt(Instant.now());
        serviceRepository.save(s);
    }

    private void apply(ServiceItem s, ServiceRequest req, UUID companyId) {
        if (req.categoryId() != null) {
            categoryRepository.findByIdAndCompanyId(req.categoryId(), companyId)
                    .orElseThrow(() -> ApiException.notFound("Service category not found."));
        }
        s.setCategoryId(req.categoryId());
        s.setName(req.name().trim());
        s.setCode(req.code());
        s.setDescription(req.description());
        s.setBasePriceInr(req.basePriceInr());
        s.setEstimatedDurationMin(req.estimatedDurationMin() > 0 ? req.estimatedDurationMin() : 60);
        s.setImageUrl(req.imageUrl());
        s.setSacHsnCode(req.sacHsnCode());
        s.setGstApplicable(req.gstApplicable());
        s.setGstRate(req.gstRate() != null ? req.gstRate() : BigDecimal.ZERO);
        String mode = req.taxMode() != null ? req.taxMode().toUpperCase() : "TAX_EXCLUSIVE";
        if (!Set.of("TAX_EXCLUSIVE", "TAX_INCLUSIVE", "EXEMPT").contains(mode)) {
            throw ApiException.badRequest("Invalid tax mode.");
        }
        s.setTaxMode(req.gstApplicable() ? mode : "EXEMPT");
        s.setAvailable(req.available() == null || req.available());
    }

    private ServiceDto toDto(ServiceItem s) {
        String catName = s.getCategoryId() != null
                ? categoryRepository.findById(s.getCategoryId()).map(ServiceCategory::getName).orElse(null)
                : null;
        return new ServiceDto(s.getId(), s.getCategoryId(), catName, s.getName(), s.getCode(),
                s.getDescription(), s.getBasePriceInr(), s.getEstimatedDurationMin(), s.getImageUrl(),
                s.getSacHsnCode(), s.isGstApplicable(), s.getGstRate(), s.getTaxMode(), s.isAvailable());
    }

    public record CategoryRequest(@NotBlank String name, String description, String icon, Boolean active, int sortOrder) {}
    public record CategoryDto(UUID id, String name, String description, String icon, boolean active, int sortOrder) {
        static CategoryDto from(ServiceCategory c) {
            return new CategoryDto(c.getId(), c.getName(), c.getDescription(), c.getIcon(), c.isActive(), c.getSortOrder());
        }
    }

    public record ServiceRequest(
            UUID categoryId, @NotBlank String name, String code, String description,
            @NotNull BigDecimal basePriceInr, int estimatedDurationMin, String imageUrl,
            String sacHsnCode, boolean gstApplicable, BigDecimal gstRate, String taxMode, Boolean available
    ) {}

    public record ServiceDto(
            UUID id, UUID categoryId, String categoryName, String name, String code, String description,
            BigDecimal basePriceInr, int estimatedDurationMin, String imageUrl,
            String sacHsnCode, boolean gstApplicable, BigDecimal gstRate, String taxMode, boolean available
    ) {}

    @RestController
    @RequestMapping("/api/services")
    @Tag(name = "Service Catalog")
    public static class CatalogController {
        private final CatalogService service;

        public CatalogController(CatalogService service) {
            this.service = service;
        }

        @GetMapping("/categories")
        public ApiResponse<List<CategoryDto>> categories() {
            return ApiResponse.ok(service.listCategories());
        }

        @PostMapping("/categories")
        @PreAuthorize("hasAnyRole('COMPANY_OWNER','ADMIN')")
        public ApiResponse<CategoryDto> createCategory(@Valid @RequestBody CategoryRequest req) {
            return ApiResponse.ok("Category created.", service.createCategory(req));
        }

        @PutMapping("/categories/{id}")
        @PreAuthorize("hasAnyRole('COMPANY_OWNER','ADMIN')")
        public ApiResponse<CategoryDto> updateCategory(@PathVariable UUID id, @Valid @RequestBody CategoryRequest req) {
            return ApiResponse.ok("Category updated.", service.updateCategory(id, req));
        }

        @GetMapping
        public ApiResponse<List<ServiceDto>> list(@RequestParam(defaultValue = "false") boolean availableOnly) {
            return ApiResponse.ok(service.listServices(availableOnly));
        }

        @PostMapping
        @PreAuthorize("hasAnyRole('COMPANY_OWNER','ADMIN')")
        public ApiResponse<ServiceDto> create(@Valid @RequestBody ServiceRequest req) {
            return ApiResponse.ok("Service created.", service.createService(req));
        }

        @PutMapping("/{id}")
        @PreAuthorize("hasAnyRole('COMPANY_OWNER','ADMIN')")
        public ApiResponse<ServiceDto> update(@PathVariable UUID id, @Valid @RequestBody ServiceRequest req) {
            return ApiResponse.ok("Service updated.", service.updateService(id, req));
        }

        @DeleteMapping("/{id}")
        @PreAuthorize("hasAnyRole('COMPANY_OWNER','ADMIN')")
        public ApiResponse<Void> delete(@PathVariable UUID id) {
            service.deleteService(id);
            return ApiResponse.message("Service removed.");
        }
    }
}
