package com.taskorbit.modules.company;

import com.taskorbit.common.ApiException;
import com.taskorbit.common.ApiResponse;
import com.taskorbit.domain.entity.*;
import com.taskorbit.domain.repository.*;
import com.taskorbit.modules.audit.AuditService;
import com.taskorbit.modules.subscription.SubscriptionService;
import com.taskorbit.security.TenantContext;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.*;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.Set;
import java.util.UUID;

@Service
public class CompanyService {

    private final CompanyRepository companyRepository;
    private final CompanySettingsRepository settingsRepository;
    private final CompanyHolidayRepository holidayRepository;
    private final UserAccountRepository userRepository;
    private final RoleRepository roleRepository;
    private final SubscriptionService subscriptionService;
    private final AuditService auditService;
    private final PasswordEncoder passwordEncoder;

    public CompanyService(
            CompanyRepository companyRepository,
            CompanySettingsRepository settingsRepository,
            CompanyHolidayRepository holidayRepository,
            UserAccountRepository userRepository,
            RoleRepository roleRepository,
            SubscriptionService subscriptionService,
            AuditService auditService,
            PasswordEncoder passwordEncoder
    ) {
        this.companyRepository = companyRepository;
        this.settingsRepository = settingsRepository;
        this.holidayRepository = holidayRepository;
        this.userRepository = userRepository;
        this.roleRepository = roleRepository;
        this.subscriptionService = subscriptionService;
        this.auditService = auditService;
        this.passwordEncoder = passwordEncoder;
    }

    public CompanyProfileDto getCompanyProfile() {
        UUID companyId = TenantContext.requireCompanyId();
        Company c = companyRepository.findById(companyId)
                .orElseThrow(() -> ApiException.notFound("Company not found."));
        return CompanyProfileDto.from(c);
    }

    @Transactional
    public CompanyProfileDto updateCompanyProfile(UpdateCompanyRequest req) {
        UUID companyId = TenantContext.requireCompanyId();
        Company c = companyRepository.findById(companyId)
                .orElseThrow(() -> ApiException.notFound("Company not found."));
        c.setName(req.name().trim());
        c.setBusinessCategory(req.businessCategory().trim());
        c.setOwnerName(req.ownerName().trim());
        c.setPhone(req.phone().trim());
        c.setGstin(req.gstin() != null && !req.gstin().isBlank() ? req.gstin().trim().toUpperCase() : null);
        c.setAddressLine(req.addressLine().trim());
        c.setCity(req.city().trim());
        c.setDistrict(req.district());
        c.setState(req.state().trim());
        c.setPinCode(req.pinCode().trim());
        if (req.logoUrl() != null) c.setLogoUrl(req.logoUrl());
        c = companyRepository.save(c);
        auditService.log(companyId, "COMPANY_UPDATED", "COMPANY", companyId.toString(), "Updated company profile");
        return CompanyProfileDto.from(c);
    }

    @Transactional
    public CompanyProfileDto completeOnboarding() {
        UUID companyId = TenantContext.requireCompanyId();
        Company c = companyRepository.findById(companyId)
                .orElseThrow(() -> ApiException.notFound("Company not found."));
        c.setOnboardingCompleted(true);
        c = companyRepository.save(c);
        return CompanyProfileDto.from(c);
    }

    public CompanySettingsDto getSettings() {
        UUID companyId = TenantContext.requireCompanyId();
        CompanySettings s = settingsRepository.findByCompanyId(companyId).orElseGet(() -> {
            CompanySettings created = new CompanySettings();
            created.setCompanyId(companyId);
            return settingsRepository.save(created);
        });
        return CompanySettingsDto.from(s);
    }

    @Transactional
    public CompanySettingsDto updateSettings(CompanySettingsDto req) {
        UUID companyId = TenantContext.requireCompanyId();
        CompanySettings s = settingsRepository.findByCompanyId(companyId).orElseGet(() -> {
            CompanySettings created = new CompanySettings();
            created.setCompanyId(companyId);
            return created;
        });
        if (req.invoicePrefix() != null && !req.invoicePrefix().isBlank()) s.setInvoicePrefix(req.invoicePrefix().toUpperCase().trim());
        if (req.defaultGstMode() != null) s.setDefaultGstMode(req.defaultGstMode());
        if (req.defaultGstRate() != null) s.setDefaultGstRate(req.defaultGstRate());
        s.setTaxRegistered(req.taxRegistered());
        s.setPlaceOfSupplyState(req.placeOfSupplyState());
        s.setInvoiceTerms(req.invoiceTerms());
        s.setInvoiceFooter(req.invoiceFooter());
        s.setPaymentUpiId(req.paymentUpiId());
        s.setBankAccountName(req.bankAccountName());
        s.setBankAccountNumber(req.bankAccountNumber());
        s.setBankIfsc(req.bankIfsc());
        s.setRazorpayEnabled(req.razorpayEnabled());
        s.setCashPaymentEnabled(req.cashPaymentEnabled());
        if (req.workingDaysCsv() != null) s.setWorkingDaysCsv(req.workingDaysCsv());
        if (req.workingHoursStart() != null) s.setWorkingHoursStart(req.workingHoursStart());
        if (req.workingHoursEnd() != null) s.setWorkingHoursEnd(req.workingHoursEnd());
        if (req.slotDurationMinutes() >= 15) s.setSlotDurationMinutes(req.slotDurationMinutes());
        s.setServicePinCodes(req.servicePinCodes());
        s.setLocationTrackingEnabled(req.locationTrackingEnabled());
        if (req.locationRetentionDays() >= 1) s.setLocationRetentionDays(req.locationRetentionDays());
        s.setEmailNotificationsEnabled(req.emailNotificationsEnabled());
        s.setWhatsappOptInEnabled(req.whatsappOptInEnabled());
        s.setInAppNotificationsEnabled(req.inAppNotificationsEnabled());
        if (req.einvoiceIntegrationMode() != null) s.setEinvoiceIntegrationMode(req.einvoiceIntegrationMode());
        s = settingsRepository.save(s);
        auditService.log(companyId, "SETTINGS_UPDATED", "COMPANY_SETTINGS", s.getId().toString(), "Updated company settings");
        return CompanySettingsDto.from(s);
    }

    public List<HolidayDto> listHolidays() {
        return holidayRepository.findByCompanyIdOrderByHolidayDateAsc(TenantContext.requireCompanyId())
                .stream().map(HolidayDto::from).toList();
    }

    @Transactional
    public HolidayDto addHoliday(CreateHolidayRequest req) {
        UUID companyId = TenantContext.requireCompanyId();
        if (holidayRepository.existsByCompanyIdAndHolidayDate(companyId, req.holidayDate())) {
            throw ApiException.conflict("A holiday is already configured on that date.");
        }
        CompanyHoliday h = new CompanyHoliday();
        h.setCompanyId(companyId);
        h.setHolidayDate(req.holidayDate());
        h.setName(req.name().trim());
        return HolidayDto.from(holidayRepository.save(h));
    }

    @Transactional
    public void deleteHoliday(UUID id) {
        CompanyHoliday h = holidayRepository.findByIdAndCompanyId(id, TenantContext.requireCompanyId())
                .orElseThrow(() -> ApiException.notFound("Holiday not found."));
        holidayRepository.delete(h);
    }

    public List<TeamMemberDto> listTeam() {
        UUID companyId = TenantContext.requireCompanyId();
        return userRepository.findByCompanyIdAndDeletedAtIsNull(companyId).stream()
                .map(TeamMemberDto::from).toList();
    }

    @Transactional
    public TeamMemberDto createTeamMember(CreateTeamMemberRequest req) {
        UUID companyId = TenantContext.requireCompanyId();
        subscriptionService.enforceUserLimit(companyId);
        String email = req.email().trim().toLowerCase();
        if (userRepository.existsByEmailIgnoreCase(email)) {
            throw ApiException.conflict("A user with this email already exists.");
        }
        String roleName = req.role().toUpperCase();
        if (!Set.of("ADMIN", "DISPATCHER", "TECHNICIAN", "COMPANY_OWNER").contains(roleName)) {
            throw ApiException.badRequest("Invalid team role. Allowed: ADMIN, DISPATCHER, TECHNICIAN.");
        }
        Role role = roleRepository.findByName(roleName)
                .orElseGet(() -> roleRepository.save(new Role(roleName, roleName)));
        UserAccount u = new UserAccount();
        u.setCompanyId(companyId);
        u.setFullName(req.fullName().trim());
        u.setEmail(email);
        u.setPhone(req.phone());
        u.setPasswordHash(passwordEncoder.encode(req.password()));
        u.setStatus("ACTIVE");
        u.setRoles(Set.of(role));
        u = userRepository.save(u);
        auditService.log(companyId, "TEAM_MEMBER_ADDED", "USER", u.getId().toString(),
                "Added " + u.getEmail() + " with role " + roleName);
        return TeamMemberDto.from(u);
    }

    @Transactional
    public TeamMemberDto updateTeamMemberStatus(UUID userId, String status) {
        UUID companyId = TenantContext.requireCompanyId();
        UserAccount u = userRepository.findByIdAndCompanyIdAndDeletedAtIsNull(userId, companyId)
                .orElseThrow(() -> ApiException.notFound("Team member not found."));
        if (!Set.of("ACTIVE", "INACTIVE", "SUSPENDED").contains(status.toUpperCase())) {
            throw ApiException.badRequest("Invalid status.");
        }
        u.setStatus(status.toUpperCase());
        return TeamMemberDto.from(userRepository.save(u));
    }

    public record CompanyProfileDto(
            UUID id, String name, String slug, String businessCategory, String ownerName,
            String email, String phone, String gstin, String addressLine, String city,
            String district, String state, String pinCode, String logoUrl, String status,
            boolean onboardingCompleted, Instant trialEndsAt
    ) {
        static CompanyProfileDto from(Company c) {
            return new CompanyProfileDto(c.getId(), c.getName(), c.getSlug(), c.getBusinessCategory(),
                    c.getOwnerName(), c.getEmail(), c.getPhone(), c.getGstin(), c.getAddressLine(),
                    c.getCity(), c.getDistrict(), c.getState(), c.getPinCode(), c.getLogoUrl(),
                    c.getStatus(), c.isOnboardingCompleted(), c.getTrialEndsAt());
        }
    }

    public record UpdateCompanyRequest(
            @NotBlank String name, @NotBlank String businessCategory, @NotBlank String ownerName,
            @NotBlank String phone, String gstin, @NotBlank String addressLine,
            @NotBlank String city, String district, @NotBlank String state, @NotBlank String pinCode,
            String logoUrl
    ) {}

    public record CompanySettingsDto(
            String invoicePrefix, String defaultGstMode, BigDecimal defaultGstRate,
            boolean taxRegistered, String placeOfSupplyState, String invoiceTerms, String invoiceFooter,
            String paymentUpiId, String bankAccountName, String bankAccountNumber, String bankIfsc,
            boolean razorpayEnabled, boolean cashPaymentEnabled,
            String workingDaysCsv, String workingHoursStart, String workingHoursEnd,
            int slotDurationMinutes, String servicePinCodes,
            boolean locationTrackingEnabled, int locationRetentionDays,
            boolean emailNotificationsEnabled, boolean whatsappOptInEnabled, boolean inAppNotificationsEnabled,
            String einvoiceIntegrationMode, String timezone, String currency
    ) {
        static CompanySettingsDto from(CompanySettings s) {
            return new CompanySettingsDto(s.getInvoicePrefix(), s.getDefaultGstMode(), s.getDefaultGstRate(),
                    s.isTaxRegistered(), s.getPlaceOfSupplyState(), s.getInvoiceTerms(), s.getInvoiceFooter(),
                    s.getPaymentUpiId(), s.getBankAccountName(), s.getBankAccountNumber(), s.getBankIfsc(),
                    s.isRazorpayEnabled(), s.isCashPaymentEnabled(),
                    s.getWorkingDaysCsv(), s.getWorkingHoursStart(), s.getWorkingHoursEnd(),
                    s.getSlotDurationMinutes(), s.getServicePinCodes(),
                    s.isLocationTrackingEnabled(), s.getLocationRetentionDays(),
                    s.isEmailNotificationsEnabled(), s.isWhatsappOptInEnabled(), s.isInAppNotificationsEnabled(),
                    s.getEinvoiceIntegrationMode(), s.getTimezone(), s.getCurrency());
        }
    }

    public record HolidayDto(UUID id, LocalDate holidayDate, String name) {
        static HolidayDto from(CompanyHoliday h) {
            return new HolidayDto(h.getId(), h.getHolidayDate(), h.getName());
        }
    }

    public record CreateHolidayRequest(@NotNull LocalDate holidayDate, @NotBlank String name) {}

    public record TeamMemberDto(
            UUID id, String fullName, String email, String phone, String status,
            List<String> roles, Instant lastLoginAt, Instant createdAt
    ) {
        static TeamMemberDto from(UserAccount u) {
            return new TeamMemberDto(u.getId(), u.getFullName(), u.getEmail(), u.getPhone(),
                    u.getStatus(), u.getRoleNames().stream().sorted().toList(), u.getLastLoginAt(), u.getCreatedAt());
        }
    }

    public record CreateTeamMemberRequest(
            @NotBlank String fullName, @NotBlank @Email String email, String phone,
            @NotBlank @Size(min = 8, max = 100) String password, @NotBlank String role
    ) {}

    @RestController
    @RequestMapping("/api")
    @Tag(name = "Company & Team")
    public static class CompanyController {
        private final CompanyService service;

        public CompanyController(CompanyService service) {
            this.service = service;
        }

        @GetMapping("/companies/current")
        public ApiResponse<CompanyProfileDto> profile() {
            return ApiResponse.ok(service.getCompanyProfile());
        }

        @PutMapping("/companies/current")
        @PreAuthorize("hasAnyRole('COMPANY_OWNER','ADMIN')")
        public ApiResponse<CompanyProfileDto> updateProfile(@Valid @RequestBody UpdateCompanyRequest req) {
            return ApiResponse.ok("Company profile updated.", service.updateCompanyProfile(req));
        }

        @PostMapping("/companies/complete-onboarding")
        @PreAuthorize("hasAnyRole('COMPANY_OWNER','ADMIN')")
        public ApiResponse<CompanyProfileDto> completeOnboarding() {
            return ApiResponse.ok("Onboarding completed.", service.completeOnboarding());
        }

        @GetMapping("/settings")
        @PreAuthorize("hasAnyRole('COMPANY_OWNER','ADMIN','DISPATCHER')")
        public ApiResponse<CompanySettingsDto> settings() {
            return ApiResponse.ok(service.getSettings());
        }

        @PutMapping("/settings")
        @PreAuthorize("hasAnyRole('COMPANY_OWNER','ADMIN')")
        public ApiResponse<CompanySettingsDto> updateSettings(@RequestBody CompanySettingsDto req) {
            return ApiResponse.ok("Settings saved.", service.updateSettings(req));
        }

        @GetMapping("/settings/holidays")
        public ApiResponse<List<HolidayDto>> holidays() {
            return ApiResponse.ok(service.listHolidays());
        }

        @PostMapping("/settings/holidays")
        @PreAuthorize("hasAnyRole('COMPANY_OWNER','ADMIN')")
        public ApiResponse<HolidayDto> addHoliday(@Valid @RequestBody CreateHolidayRequest req) {
            return ApiResponse.ok("Holiday added.", service.addHoliday(req));
        }

        @DeleteMapping("/settings/holidays/{id}")
        @PreAuthorize("hasAnyRole('COMPANY_OWNER','ADMIN')")
        public ApiResponse<Void> deleteHoliday(@PathVariable UUID id) {
            service.deleteHoliday(id);
            return ApiResponse.message("Holiday deleted.");
        }

        @GetMapping("/users")
        @PreAuthorize("hasAnyRole('COMPANY_OWNER','ADMIN','DISPATCHER')")
        public ApiResponse<List<TeamMemberDto>> team() {
            return ApiResponse.ok(service.listTeam());
        }

        @PostMapping("/users")
        @PreAuthorize("hasAnyRole('COMPANY_OWNER','ADMIN')")
        public ApiResponse<TeamMemberDto> addTeamMember(@Valid @RequestBody CreateTeamMemberRequest req) {
            return ApiResponse.ok("Team member created.", service.createTeamMember(req));
        }

        @PatchMapping("/users/{id}/status")
        @PreAuthorize("hasAnyRole('COMPANY_OWNER','ADMIN')")
        public ApiResponse<TeamMemberDto> updateStatus(@PathVariable UUID id, @RequestParam String status) {
            return ApiResponse.ok("User status updated.", service.updateTeamMemberStatus(id, status));
        }
    }
}
