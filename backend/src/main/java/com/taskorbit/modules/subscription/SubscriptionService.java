package com.taskorbit.modules.subscription;

import com.taskorbit.common.ApiException;
import com.taskorbit.common.ApiResponse;
import com.taskorbit.common.IstTime;
import com.taskorbit.domain.entity.Subscription;
import com.taskorbit.domain.entity.SubscriptionPayment;
import com.taskorbit.domain.entity.SubscriptionPlan;
import com.taskorbit.domain.repository.*;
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
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;

@Service
public class SubscriptionService {

    private final SubscriptionPlanRepository planRepository;
    private final SubscriptionRepository subscriptionRepository;
    private final SubscriptionPaymentRepository subPaymentRepository;
    private final TechnicianRepository technicianRepository;
    private final CustomerRepository customerRepository;
    private final JobRepository jobRepository;
    private final UserAccountRepository userRepository;
    private final AuditService auditService;

    public SubscriptionService(
            SubscriptionPlanRepository planRepository,
            SubscriptionRepository subscriptionRepository,
            SubscriptionPaymentRepository subPaymentRepository,
            TechnicianRepository technicianRepository,
            CustomerRepository customerRepository,
            JobRepository jobRepository,
            UserAccountRepository userRepository,
            AuditService auditService
    ) {
        this.planRepository = planRepository;
        this.subscriptionRepository = subscriptionRepository;
        this.subPaymentRepository = subPaymentRepository;
        this.technicianRepository = technicianRepository;
        this.customerRepository = customerRepository;
        this.jobRepository = jobRepository;
        this.userRepository = userRepository;
        this.auditService = auditService;
    }

    public List<PlanDto> listActivePlans() {
        return planRepository.findByActiveTrueOrderBySortOrderAsc().stream().map(PlanDto::from).toList();
    }

    public SubscriptionPlan getCurrentPlan(UUID companyId) {
        return subscriptionRepository.findFirstByCompanyIdOrderByCreatedAtDesc(companyId)
                .flatMap(sub -> planRepository.findById(sub.getPlanId()))
                .orElseGet(() -> planRepository.findByCode("FREE")
                        .orElseThrow(() -> ApiException.notFound("Default subscription plan is not configured.")));
    }

    public void enforceTechnicianLimit(UUID companyId) {
        SubscriptionPlan plan = getCurrentPlan(companyId);
        long current = technicianRepository.countByCompanyIdAndDeletedAtIsNull(companyId);
        if (current >= plan.getMaxTechnicians()) {
            throw ApiException.limitExceeded("Your " + plan.getName() + " plan allows up to "
                    + plan.getMaxTechnicians() + " technicians. Upgrade to add more.");
        }
    }

    public void enforceCustomerLimit(UUID companyId) {
        SubscriptionPlan plan = getCurrentPlan(companyId);
        long current = customerRepository.countByCompanyIdAndDeletedAtIsNull(companyId);
        if (current >= plan.getMaxCustomers()) {
            throw ApiException.limitExceeded("Your " + plan.getName() + " plan allows up to "
                    + plan.getMaxCustomers() + " customers. Upgrade to add more.");
        }
    }

    public void enforceMonthlyJobLimit(UUID companyId) {
        SubscriptionPlan plan = getCurrentPlan(companyId);
        LocalDate start = IstTime.today().withDayOfMonth(1);
        LocalDate end = start.withDayOfMonth(start.lengthOfMonth());
        long count = jobRepository.countByCompanyIdAndScheduledDateBetweenAndDeletedAtIsNull(companyId, start, end);
        if (count >= plan.getMaxMonthlyJobs()) {
            throw ApiException.limitExceeded("Your " + plan.getName() + " plan allows up to "
                    + plan.getMaxMonthlyJobs() + " jobs/month. Upgrade to continue creating jobs.");
        }
    }

    public void enforceUserLimit(UUID companyId) {
        SubscriptionPlan plan = getCurrentPlan(companyId);
        long current = userRepository.countByCompanyIdAndDeletedAtIsNull(companyId);
        if (current >= plan.getMaxUsers()) {
            throw ApiException.limitExceeded("Your " + plan.getName() + " plan allows up to "
                    + plan.getMaxUsers() + " team members. Upgrade to add more.");
        }
    }

    @Transactional
    public Subscription createInitialTrial(UUID companyId, String planCode) {
        SubscriptionPlan plan = planRepository.findByCode(planCode == null ? "FREE" : planCode.toUpperCase())
                .or(() -> planRepository.findByCode("FREE"))
                .orElseThrow(() -> ApiException.notFound("Subscription plan not found."));
        LocalDate today = IstTime.today();
        boolean isFree = "FREE".equalsIgnoreCase(plan.getCode());
        Subscription sub = new Subscription();
        sub.setCompanyId(companyId);
        sub.setPlanId(plan.getId());
        sub.setStatus(isFree ? "ACTIVE" : "TRIAL");
        sub.setBillingCycle("MONTHLY");
        sub.setStartDate(today);
        sub.setEndDate(isFree ? today.plusYears(1) : today.plusDays(14));
        sub.setRenewalDate(sub.getEndDate());
        sub.setAmountInr(BigDecimal.ZERO);
        return subscriptionRepository.save(sub);
    }

    public CurrentSubscriptionDto getCurrentSubscriptionDto() {
        UUID companyId = TenantContext.requireCompanyId();
        Subscription sub = subscriptionRepository.findFirstByCompanyIdOrderByCreatedAtDesc(companyId).orElse(null);
        SubscriptionPlan plan = getCurrentPlan(companyId);
        LocalDate start = IstTime.today().withDayOfMonth(1);
        LocalDate end = start.withDayOfMonth(start.lengthOfMonth());
        UsageDto usage = new UsageDto(
                technicianRepository.countByCompanyIdAndDeletedAtIsNull(companyId), plan.getMaxTechnicians(),
                jobRepository.countByCompanyIdAndScheduledDateBetweenAndDeletedAtIsNull(companyId, start, end), plan.getMaxMonthlyJobs(),
                customerRepository.countByCompanyIdAndDeletedAtIsNull(companyId), plan.getMaxCustomers(),
                userRepository.countByCompanyIdAndDeletedAtIsNull(companyId), plan.getMaxUsers()
        );
        return new CurrentSubscriptionDto(
                sub != null ? sub.getId() : null,
                sub != null ? sub.getStatus() : "ACTIVE",
                sub != null ? sub.getBillingCycle() : "MONTHLY",
                sub != null ? sub.getStartDate() : start,
                sub != null ? sub.getEndDate() : end,
                sub != null ? sub.getRenewalDate() : end,
                sub != null ? sub.getAmountInr() : BigDecimal.ZERO,
                PlanDto.from(plan),
                usage
        );
    }

    @Transactional
    public CurrentSubscriptionDto changePlan(ChangePlanRequest req) {
        UUID companyId = TenantContext.requireCompanyId();
        SubscriptionPlan target = planRepository.findById(req.planId())
                .orElseThrow(() -> ApiException.notFound("Plan not found."));
        if (!target.isActive()) {
            throw ApiException.badRequest("Selected plan is no longer available.");
        }
        String cycle = "YEARLY".equalsIgnoreCase(req.billingCycle()) ? "YEARLY" : "MONTHLY";
        BigDecimal price = "YEARLY".equals(cycle) ? target.getYearlyPriceInr() : target.getMonthlyPriceInr();
        LocalDate today = IstTime.today();
        LocalDate endDate = "YEARLY".equals(cycle) ? today.plusYears(1) : today.plusMonths(1);

        Subscription sub = new Subscription();
        sub.setCompanyId(companyId);
        sub.setPlanId(target.getId());
        sub.setStatus("ACTIVE");
        sub.setBillingCycle(cycle);
        sub.setStartDate(today);
        sub.setEndDate(endDate);
        sub.setRenewalDate(endDate);
        sub.setAmountInr(price);
        sub = subscriptionRepository.save(sub);

        if (price.compareTo(BigDecimal.ZERO) > 0) {
            SubscriptionPayment pay = new SubscriptionPayment();
            pay.setCompanyId(companyId);
            pay.setSubscriptionId(sub.getId());
            pay.setPlanId(target.getId());
            pay.setAmountInr(price);
            pay.setPaymentMethod(req.paymentMethod() != null ? req.paymentMethod() : "TEST_MODE");
            pay.setGatewayOrderId("sub_ord_" + UUID.randomUUID().toString().substring(0, 8));
            pay.setGatewayPaymentId("sub_pay_" + UUID.randomUUID().toString().substring(0, 8));
            pay.setStatus("COMPLETED");
            pay.setPaidAt(Instant.now());
            subPaymentRepository.save(pay);
        }
        auditService.log(companyId, "SUBSCRIPTION_CHANGED", "SUBSCRIPTION", sub.getId().toString(),
                "Changed plan to " + target.getName() + " (" + cycle + ")");
        return getCurrentSubscriptionDto();
    }

    public List<SubHistoryDto> getHistory() {
        UUID companyId = TenantContext.requireCompanyId();
        return subscriptionRepository.findByCompanyIdOrderByCreatedAtDesc(companyId).stream()
                .map(s -> {
                    String planName = planRepository.findById(s.getPlanId()).map(SubscriptionPlan::getName).orElse("Plan");
                    return new SubHistoryDto(s.getId(), planName, s.getStatus(), s.getBillingCycle(),
                            s.getStartDate(), s.getEndDate(), s.getAmountInr(), s.getCreatedAt());
                }).toList();
    }

    public List<SubPaymentDto> getPayments() {
        UUID companyId = TenantContext.requireCompanyId();
        return subPaymentRepository.findByCompanyIdOrderByCreatedAtDesc(companyId).stream()
                .map(p -> new SubPaymentDto(p.getId(), p.getAmountInr(), p.getCurrency(),
                        p.getPaymentMethod(), p.getGatewayPaymentId(), p.getStatus(), p.getPaidAt()))
                .toList();
    }

    public record PlanDto(
            UUID id, String code, String name, String description,
            BigDecimal monthlyPriceInr, BigDecimal yearlyPriceInr,
            int maxTechnicians, int maxMonthlyJobs, int maxCustomers, int maxUsers,
            boolean mapsEnabled, boolean inventoryEnabled, boolean whatsappEnabled,
            boolean analyticsEnabled, boolean dispatchSmartEnabled, String featuresJson,
            boolean active, int sortOrder
    ) {
        public static PlanDto from(SubscriptionPlan p) {
            return new PlanDto(p.getId(), p.getCode(), p.getName(), p.getDescription(),
                    p.getMonthlyPriceInr(), p.getYearlyPriceInr(),
                    p.getMaxTechnicians(), p.getMaxMonthlyJobs(), p.getMaxCustomers(), p.getMaxUsers(),
                    p.isMapsEnabled(), p.isInventoryEnabled(), p.isWhatsappEnabled(),
                    p.isAnalyticsEnabled(), p.isDispatchSmartEnabled(), p.getFeaturesJson(),
                    p.isActive(), p.getSortOrder());
        }
    }

    public record UsageDto(
            long techniciansUsed, int techniciansLimit,
            long monthlyJobsUsed, int monthlyJobsLimit,
            long customersUsed, int customersLimit,
            long usersUsed, int usersLimit
    ) {}

    public record CurrentSubscriptionDto(
            UUID id, String status, String billingCycle, LocalDate startDate, LocalDate endDate,
            LocalDate renewalDate, BigDecimal amountInr, PlanDto plan, UsageDto usage
    ) {}

    public record SubHistoryDto(
            UUID id, String planName, String status, String billingCycle,
            LocalDate startDate, LocalDate endDate, BigDecimal amountInr, Instant createdAt
    ) {}

    public record SubPaymentDto(
            UUID id, BigDecimal amountInr, String currency, String paymentMethod,
            String gatewayPaymentId, String status, Instant paidAt
    ) {}

    public record ChangePlanRequest(@NotNull UUID planId, @NotBlank String billingCycle, String paymentMethod) {}

    @RestController
    @RequestMapping("/api/subscriptions")
    @Tag(name = "Subscriptions")
    public static class SubscriptionController {
        private final SubscriptionService service;

        public SubscriptionController(SubscriptionService service) {
            this.service = service;
        }

        @GetMapping("/plans")
        public ApiResponse<List<PlanDto>> plans() {
            return ApiResponse.ok(service.listActivePlans());
        }

        @GetMapping("/current")
        public ApiResponse<CurrentSubscriptionDto> current() {
            return ApiResponse.ok(service.getCurrentSubscriptionDto());
        }

        @PostMapping("/change-plan")
        @PreAuthorize("hasRole('COMPANY_OWNER')")
        public ApiResponse<CurrentSubscriptionDto> changePlan(@Valid @RequestBody ChangePlanRequest req) {
            return ApiResponse.ok("Subscription updated.", service.changePlan(req));
        }

        @GetMapping("/history")
        @PreAuthorize("hasAnyRole('COMPANY_OWNER','ADMIN')")
        public ApiResponse<List<SubHistoryDto>> history() {
            return ApiResponse.ok(service.getHistory());
        }

        @GetMapping("/payments")
        @PreAuthorize("hasAnyRole('COMPANY_OWNER','ADMIN')")
        public ApiResponse<List<SubPaymentDto>> payments() {
            return ApiResponse.ok(service.getPayments());
        }
    }
}
