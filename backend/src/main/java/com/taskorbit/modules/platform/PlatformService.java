package com.taskorbit.modules.platform;

import com.taskorbit.common.ApiException;
import com.taskorbit.common.ApiResponse;
import com.taskorbit.common.PageResponse;
import com.taskorbit.domain.entity.Company;
import com.taskorbit.domain.entity.PlatformSetting;
import com.taskorbit.domain.entity.SubscriptionPayment;
import com.taskorbit.domain.entity.SubscriptionPlan;
import com.taskorbit.domain.repository.*;
import com.taskorbit.modules.audit.AuditService;
import com.taskorbit.modules.subscription.SubscriptionService;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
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
public class PlatformService {

    private final CompanyRepository companyRepository;
    private final UserAccountRepository userRepository;
    private final SubscriptionRepository subscriptionRepository;
    private final SubscriptionPlanRepository planRepository;
    private final SubscriptionPaymentRepository subPaymentRepository;
    private final SupportTicketRepository supportRepository;
    private final PlatformSettingRepository platformSettingRepository;
    private final AuditService auditService;

    public PlatformService(
            CompanyRepository companyRepository,
            UserAccountRepository userRepository,
            SubscriptionRepository subscriptionRepository,
            SubscriptionPlanRepository planRepository,
            SubscriptionPaymentRepository subPaymentRepository,
            SupportTicketRepository supportRepository,
            PlatformSettingRepository platformSettingRepository,
            AuditService auditService
    ) {
        this.companyRepository = companyRepository;
        this.userRepository = userRepository;
        this.subscriptionRepository = subscriptionRepository;
        this.planRepository = planRepository;
        this.subPaymentRepository = subPaymentRepository;
        this.supportRepository = supportRepository;
        this.platformSettingRepository = platformSettingRepository;
        this.auditService = auditService;
    }

    public PlatformAnalyticsDto analytics() {
        BigDecimal totalSubRevenue = subPaymentRepository.findAllByOrderByCreatedAtDesc().stream()
                .filter(p -> "COMPLETED".equalsIgnoreCase(p.getStatus()))
                .map(SubscriptionPayment::getAmountInr)
                .reduce(BigDecimal.ZERO, BigDecimal::add);

        return new PlatformAnalyticsDto(
                companyRepository.countByDeletedAtIsNull(),
                companyRepository.countByDeletedAtIsNullAndStatus("ACTIVE"),
                companyRepository.countByDeletedAtIsNullAndStatus("PENDING"),
                companyRepository.countByDeletedAtIsNullAndStatus("SUSPENDED"),
                userRepository.countByDeletedAtIsNull(),
                subscriptionRepository.countByStatus("TRIAL"),
                subscriptionRepository.countByStatus("ACTIVE"),
                supportRepository.countByStatusIn(List.of("OPEN", "IN_PROGRESS", "WAITING_FOR_RESPONSE")),
                totalSubRevenue
        );
    }

    public PageResponse<PlatformCompanyDto> listCompanies(String status, int page, int size) {
        var pageable = PageRequest.of(page, size, Sort.by(Sort.Direction.DESC, "createdAt"));
        var res = (status != null && !status.isBlank())
                ? companyRepository.findByDeletedAtIsNullAndStatus(status.toUpperCase(), pageable)
                : companyRepository.findByDeletedAtIsNull(pageable);
        return PageResponse.from(res, c -> {
            String planName = subscriptionRepository.findFirstByCompanyIdOrderByCreatedAtDesc(c.getId())
                    .flatMap(s -> planRepository.findById(s.getPlanId()))
                    .map(SubscriptionPlan::getName).orElse("Free");
            long usersCount = userRepository.countByCompanyIdAndDeletedAtIsNull(c.getId());
            return new PlatformCompanyDto(c.getId(), c.getName(), c.getSlug(), c.getBusinessCategory(),
                    c.getOwnerName(), c.getEmail(), c.getPhone(), c.getCity(), c.getState(),
                    c.getStatus(), planName, usersCount, c.getCreatedAt());
        });
    }

    @Transactional
    public PlatformCompanyDto updateCompanyStatus(UUID companyId, String status) {
        if (!Set.of("ACTIVE", "PENDING", "SUSPENDED", "REJECTED").contains(status.toUpperCase())) {
            throw ApiException.badRequest("Invalid company status.");
        }
        Company c = companyRepository.findById(companyId)
                .orElseThrow(() -> ApiException.notFound("Company not found."));
        c.setStatus(status.toUpperCase());
        c = companyRepository.save(c);
        auditService.log(companyId, "COMPANY_STATUS_CHANGED", "COMPANY", companyId.toString(),
                "Status changed to " + c.getStatus());
        String planName = subscriptionRepository.findFirstByCompanyIdOrderByCreatedAtDesc(c.getId())
                .flatMap(s -> planRepository.findById(s.getPlanId()))
                .map(SubscriptionPlan::getName).orElse("Free");
        return new PlatformCompanyDto(c.getId(), c.getName(), c.getSlug(), c.getBusinessCategory(),
                c.getOwnerName(), c.getEmail(), c.getPhone(), c.getCity(), c.getState(),
                c.getStatus(), planName, userRepository.countByCompanyIdAndDeletedAtIsNull(c.getId()), c.getCreatedAt());
    }

    public List<SubscriptionService.PlanDto> listAllPlans() {
        return planRepository.findAllByOrderBySortOrderAsc().stream().map(SubscriptionService.PlanDto::from).toList();
    }

    @Transactional
    public SubscriptionService.PlanDto upsertPlan(PlanUpsertRequest req) {
        SubscriptionPlan p = (req.id() != null)
                ? planRepository.findById(req.id()).orElseThrow(() -> ApiException.notFound("Plan not found."))
                : new SubscriptionPlan();
        p.setCode(req.code().toUpperCase().trim());
        p.setName(req.name().trim());
        p.setDescription(req.description());
        p.setMonthlyPriceInr(req.monthlyPriceInr() != null ? req.monthlyPriceInr() : BigDecimal.ZERO);
        p.setYearlyPriceInr(req.yearlyPriceInr() != null ? req.yearlyPriceInr() : BigDecimal.ZERO);
        p.setMaxTechnicians(req.maxTechnicians());
        p.setMaxMonthlyJobs(req.maxMonthlyJobs());
        p.setMaxCustomers(req.maxCustomers());
        p.setMaxUsers(req.maxUsers());
        p.setMapsEnabled(req.mapsEnabled());
        p.setInventoryEnabled(req.inventoryEnabled());
        p.setWhatsappEnabled(req.whatsappEnabled());
        p.setAnalyticsEnabled(req.analyticsEnabled());
        p.setDispatchSmartEnabled(req.dispatchSmartEnabled());
        p.setActive(req.active());
        p.setSortOrder(req.sortOrder());
        if (req.featuresJson() != null) p.setFeaturesJson(req.featuresJson());
        return SubscriptionService.PlanDto.from(planRepository.save(p));
    }

    public List<SubscriptionPayment> listAllSubscriptionPayments() {
        return subPaymentRepository.findAllByOrderByCreatedAtDesc();
    }

    public List<PlatformSettingDto> listSettings() {
        return platformSettingRepository.findAll().stream()
                .map(s -> new PlatformSettingDto(s.getSettingKey(), s.getSettingValue(), s.getDescription(), s.getUpdatedAt()))
                .toList();
    }

    @Transactional
    public PlatformSettingDto updateSetting(PlatformSettingRequest req) {
        PlatformSetting s = platformSettingRepository.findBySettingKey(req.key().toUpperCase())
                .orElseGet(PlatformSetting::new);
        s.setSettingKey(req.key().toUpperCase());
        s.setSettingValue(req.value());
        if (req.description() != null) s.setDescription(req.description());
        s.setUpdatedAt(Instant.now());
        s = platformSettingRepository.save(s);
        return new PlatformSettingDto(s.getSettingKey(), s.getSettingValue(), s.getDescription(), s.getUpdatedAt());
    }

    public record PlatformAnalyticsDto(
            long totalCompanies, long activeCompanies, long pendingCompanies, long suspendedCompanies,
            long totalUsers, long trialSubscriptions, long activeSubscriptions,
            long openSupportTickets, BigDecimal totalSubscriptionRevenueInr
    ) {}

    public record PlatformCompanyDto(
            UUID id, String name, String slug, String businessCategory, String ownerName,
            String email, String phone, String city, String state, String status,
            String planName, long usersCount, Instant createdAt
    ) {}

    public record PlanUpsertRequest(
            UUID id, @NotBlank String code, @NotBlank String name, String description,
            BigDecimal monthlyPriceInr, BigDecimal yearlyPriceInr,
            int maxTechnicians, int maxMonthlyJobs, int maxCustomers, int maxUsers,
            boolean mapsEnabled, boolean inventoryEnabled, boolean whatsappEnabled,
            boolean analyticsEnabled, boolean dispatchSmartEnabled, String featuresJson,
            boolean active, int sortOrder
    ) {}

    public record PlatformSettingDto(String key, String value, String description, Instant updatedAt) {}
    public record PlatformSettingRequest(@NotBlank String key, String value, String description) {}

    public record PlatformSubPaymentDto(
            UUID id, UUID companyId, BigDecimal amountInr, String paymentMethod,
            String gatewayPaymentId, String status, Instant paidAt
    ) {}

    @RestController
    @RequestMapping("/api/platform")
    @PreAuthorize("hasRole('SUPER_ADMIN')")
    @Tag(name = "Platform Super Admin")
    public static class PlatformController {
        private final PlatformService service;

        public PlatformController(PlatformService service) {
            this.service = service;
        }

        @GetMapping("/analytics")
        public ApiResponse<PlatformAnalyticsDto> analytics() {
            return ApiResponse.ok(service.analytics());
        }

        @GetMapping("/companies")
        public ApiResponse<PageResponse<PlatformCompanyDto>> companies(
                @RequestParam(required = false) String status,
                @RequestParam(defaultValue = "0") int page,
                @RequestParam(defaultValue = "20") int size
        ) {
            return ApiResponse.ok(service.listCompanies(status, page, size));
        }

        @PatchMapping("/companies/{companyId}/status")
        public ApiResponse<PlatformCompanyDto> updateCompanyStatus(
                @PathVariable UUID companyId,
                @RequestParam String status
        ) {
            return ApiResponse.ok("Company status updated.", service.updateCompanyStatus(companyId, status));
        }

        @GetMapping("/plans")
        public ApiResponse<List<SubscriptionService.PlanDto>> plans() {
            return ApiResponse.ok(service.listAllPlans());
        }

        @PostMapping("/plans")
        public ApiResponse<SubscriptionService.PlanDto> savePlan(@Valid @RequestBody PlanUpsertRequest req) {
            return ApiResponse.ok("Plan saved.", service.upsertPlan(req));
        }

        @GetMapping("/payments")
        public ApiResponse<List<PlatformSubPaymentDto>> payments() {
            var dtos = service.listAllSubscriptionPayments().stream()
                    .map(p -> new PlatformSubPaymentDto(p.getId(), p.getCompanyId(), p.getAmountInr(),
                            p.getPaymentMethod(), p.getGatewayPaymentId(), p.getStatus(), p.getPaidAt()))
                    .toList();
            return ApiResponse.ok(dtos);
        }

        @GetMapping("/settings")
        public ApiResponse<List<PlatformSettingDto>> settings() {
            return ApiResponse.ok(service.listSettings());
        }

        @PutMapping("/settings")
        public ApiResponse<PlatformSettingDto> updateSetting(@Valid @RequestBody PlatformSettingRequest req) {
            return ApiResponse.ok("Platform setting updated.", service.updateSetting(req));
        }
    }
}
