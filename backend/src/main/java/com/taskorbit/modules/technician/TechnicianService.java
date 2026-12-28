package com.taskorbit.modules.technician;

import com.taskorbit.common.ApiException;
import com.taskorbit.common.ApiResponse;
import com.taskorbit.common.PageResponse;
import com.taskorbit.domain.entity.*;
import com.taskorbit.domain.repository.*;
import com.taskorbit.modules.audit.AuditService;
import com.taskorbit.modules.subscription.SubscriptionService;
import com.taskorbit.security.AuthPrincipal;
import com.taskorbit.security.TenantContext;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.*;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import java.util.Set;
import java.util.UUID;

@Service
public class TechnicianService {

    private final TechnicianRepository technicianRepository;
    private final TechnicianSkillRepository skillRepository;
    private final TechnicianAvailabilityRepository availabilityRepository;
    private final TechnicianLocationRepository locationRepository;
    private final UserAccountRepository userRepository;
    private final RoleRepository roleRepository;
    private final JobRepository jobRepository;
    private final ReviewRepository reviewRepository;
    private final SubscriptionService subscriptionService;
    private final AuditService auditService;
    private final PasswordEncoder passwordEncoder;

    public TechnicianService(
            TechnicianRepository technicianRepository,
            TechnicianSkillRepository skillRepository,
            TechnicianAvailabilityRepository availabilityRepository,
            TechnicianLocationRepository locationRepository,
            UserAccountRepository userRepository,
            RoleRepository roleRepository,
            JobRepository jobRepository,
            ReviewRepository reviewRepository,
            SubscriptionService subscriptionService,
            AuditService auditService,
            PasswordEncoder passwordEncoder
    ) {
        this.technicianRepository = technicianRepository;
        this.skillRepository = skillRepository;
        this.availabilityRepository = availabilityRepository;
        this.locationRepository = locationRepository;
        this.userRepository = userRepository;
        this.roleRepository = roleRepository;
        this.jobRepository = jobRepository;
        this.reviewRepository = reviewRepository;
        this.subscriptionService = subscriptionService;
        this.auditService = auditService;
        this.passwordEncoder = passwordEncoder;
    }

    public PageResponse<TechnicianDto> search(String q, String availability, int page, int size) {
        UUID companyId = TenantContext.requireCompanyId();
        String query = (q != null && !q.isBlank()) ? q.trim() : null;
        String av = (availability != null && !availability.isBlank()) ? availability.toUpperCase() : null;
        var res = technicianRepository.search(companyId, query, av,
                PageRequest.of(page, size, Sort.by(Sort.Direction.ASC, "fullName")));
        return PageResponse.from(res, this::toDto);
    }

    public TechnicianDto get(UUID id) {
        return toDto(requireTech(id));
    }

    public TechnicianDto getMe() {
        AuthPrincipal user = TenantContext.currentUser();
        Technician t = technicianRepository.findByUserIdAndCompanyIdAndDeletedAtIsNull(user.userId(), user.companyId())
                .orElseThrow(() -> ApiException.notFound("Technician profile is not linked to this account."));
        return toDto(t);
    }

    @Transactional
    public TechnicianDto create(TechnicianRequest req) {
        UUID companyId = TenantContext.requireCompanyId();
        subscriptionService.enforceTechnicianLimit(companyId);

        Technician t = new Technician();
        t.setCompanyId(companyId);
        apply(t, req);

        // Optionally create login account for technician
        if (req.createLoginAccount() && req.email() != null && !req.email().isBlank()
                && req.loginPassword() != null && req.loginPassword().length() >= 8) {
            String email = req.email().trim().toLowerCase();
            if (userRepository.existsByEmailIgnoreCase(email)) {
                throw ApiException.conflict("Login email is already registered.");
            }
            Role techRole = roleRepository.findByName("TECHNICIAN")
                    .orElseGet(() -> roleRepository.save(new Role("TECHNICIAN", "Field technician")));
            UserAccount user = new UserAccount();
            user.setCompanyId(companyId);
            user.setFullName(req.fullName().trim());
            user.setEmail(email);
            user.setPhone(req.phone().trim());
            user.setPasswordHash(passwordEncoder.encode(req.loginPassword()));
            user.setStatus("ACTIVE");
            user.setRoles(Set.of(techRole));
            user = userRepository.save(user);
            t.setUserId(user.getId());
        }

        t = technicianRepository.save(t);
        saveSkills(companyId, t.getId(), req.skills());
        auditService.log(companyId, "TECHNICIAN_CREATED", "TECHNICIAN", t.getId().toString(),
                "Added technician " + t.getFullName());
        return toDto(t);
    }

    @Transactional
    public TechnicianDto update(UUID id, TechnicianRequest req) {
        Technician t = requireTech(id);
        apply(t, req);
        t = technicianRepository.save(t);
        if (req.skills() != null) {
            saveSkills(t.getCompanyId(), t.getId(), req.skills());
        }
        return toDto(t);
    }

    @Transactional
    public TechnicianDto updateAvailability(UUID id, String availabilityStatus, String workingStatus) {
        Technician t = requireTech(id);
        if (availabilityStatus != null && Set.of("AVAILABLE", "BUSY", "OFF_DUTY", "ON_LEAVE").contains(availabilityStatus.toUpperCase())) {
            t.setAvailabilityStatus(availabilityStatus.toUpperCase());
        }
        if (workingStatus != null && !workingStatus.isBlank()) {
            t.setWorkingStatus(workingStatus.toUpperCase());
        }
        return toDto(technicianRepository.save(t));
    }

    @Transactional
    public TechnicianDto setLocationConsent(UUID id, boolean consent) {
        Technician t = requireTech(id);
        AuthPrincipal user = TenantContext.currentUser();
        if (!user.isStaff() && (t.getUserId() == null || !t.getUserId().equals(user.userId()))) {
            throw ApiException.forbidden("You can only update your own location tracking consent.");
        }
        t.setLocationTrackingConsent(consent);
        if (consent) {
            t.setConsentGrantedAt(Instant.now());
        } else {
            t.setLastLatitude(null);
            t.setLastLongitude(null);
            t.setLastLocationUpdatedAt(null);
        }
        auditService.log(t.getCompanyId(), "TECH_LOCATION_CONSENT", "TECHNICIAN", t.getId().toString(),
                "Consent set to " + consent);
        return toDto(technicianRepository.save(t));
    }

    @Transactional
    public void recordLocation(UUID id, LocationUpdateRequest req) {
        Technician t = requireTech(id);
        if (!t.isLocationTrackingConsent()) {
            throw ApiException.forbidden("Location tracking requires explicit technician consent.");
        }
        TechnicianLocation loc = new TechnicianLocation();
        loc.setCompanyId(t.getCompanyId());
        loc.setTechnicianId(t.getId());
        loc.setLatitude(req.latitude());
        loc.setLongitude(req.longitude());
        loc.setAccuracyMeters(req.accuracyMeters());
        locationRepository.save(loc);

        t.setLastLatitude(req.latitude());
        t.setLastLongitude(req.longitude());
        t.setLastLocationUpdatedAt(Instant.now());
        technicianRepository.save(t);
    }

    @Transactional
    public void toggleActive(UUID id, boolean active) {
        Technician t = requireTech(id);
        t.setActive(active);
        if (!active) t.setAvailabilityStatus("OFF_DUTY");
        technicianRepository.save(t);
    }

    private void saveSkills(UUID companyId, UUID techId, List<String> skills) {
        if (skills == null) return;
        skillRepository.deleteByCompanyIdAndTechnicianId(companyId, techId);
        skills.stream().map(String::trim).filter(s -> !s.isBlank()).distinct().forEach(skillName -> {
            TechnicianSkill sk = new TechnicianSkill();
            sk.setCompanyId(companyId);
            sk.setTechnicianId(techId);
            sk.setSkillName(skillName);
            sk.setProficiency("CERTIFIED");
            skillRepository.save(sk);
        });
    }

    private Technician requireTech(UUID id) {
        return technicianRepository.findByIdAndCompanyIdAndDeletedAtIsNull(id, TenantContext.requireCompanyId())
                .orElseThrow(() -> ApiException.notFound("Technician not found."));
    }

    private void apply(Technician t, TechnicianRequest req) {
        t.setFullName(req.fullName().trim());
        t.setPhone(req.phone().trim());
        t.setEmail(req.email() != null && !req.email().isBlank() ? req.email().trim().toLowerCase() : null);
        t.setExperienceYears(req.experienceYears() != null ? req.experienceYears() : BigDecimal.ZERO);
        t.setWorkingArea(req.workingArea());
        t.setPinCodesServed(req.pinCodesServed());
        t.setServiceCategoriesCsv(req.serviceCategoriesCsv());
        if (req.availabilityStatus() != null && Set.of("AVAILABLE", "BUSY", "OFF_DUTY", "ON_LEAVE").contains(req.availabilityStatus().toUpperCase())) {
            t.setAvailabilityStatus(req.availabilityStatus().toUpperCase());
        }
        if (req.active() != null) t.setActive(req.active());
    }

    public TechnicianDto toDto(Technician t) {
        UUID companyId = t.getCompanyId();
        List<String> skills = skillRepository.findByCompanyIdAndTechnicianId(companyId, t.getId())
                .stream().map(TechnicianSkill::getSkillName).toList();
        long completedJobs = jobRepository.countByCompanyIdAndTechnicianIdAndStatusAndDeletedAtIsNull(companyId, t.getId(), "COMPLETED");
        long assignedActive = jobRepository.countByCompanyIdAndTechnicianIdAndStatusAndDeletedAtIsNull(companyId, t.getId(), "ASSIGNED")
                + jobRepository.countByCompanyIdAndTechnicianIdAndStatusAndDeletedAtIsNull(companyId, t.getId(), "IN_PROGRESS");
        // Only expose GPS coordinates when explicit consent is granted
        Double lat = t.isLocationTrackingConsent() ? t.getLastLatitude() : null;
        Double lng = t.isLocationTrackingConsent() ? t.getLastLongitude() : null;
        return new TechnicianDto(t.getId(), t.getUserId(), t.getFullName(), t.getPhone(), t.getEmail(),
                t.getProfileImageUrl(), t.getExperienceYears(), t.getWorkingArea(), t.getPinCodesServed(),
                t.getServiceCategoriesCsv(), skills, t.getAvailabilityStatus(), t.getWorkingStatus(),
                t.isLocationTrackingConsent(), lat, lng, t.getLastLocationUpdatedAt(),
                t.getRatingAvg(), completedJobs, assignedActive, t.isActive(), t.getCreatedAt());
    }

    public record TechnicianRequest(
            @NotBlank String fullName, @NotBlank String phone, @Email String email,
            BigDecimal experienceYears, String workingArea, String pinCodesServed,
            String serviceCategoriesCsv, List<String> skills, String availabilityStatus,
            Boolean active, boolean createLoginAccount, String loginPassword
    ) {}

    public record LocationUpdateRequest(double latitude, double longitude, Double accuracyMeters) {}
    public record AvailabilityUpdateRequest(String availabilityStatus, String workingStatus) {}

    public record TechnicianDto(
            UUID id, UUID userId, String fullName, String phone, String email, String profileImageUrl,
            BigDecimal experienceYears, String workingArea, String pinCodesServed, String serviceCategoriesCsv,
            List<String> skills, String availabilityStatus, String workingStatus,
            boolean locationTrackingConsent, Double lastLatitude, Double lastLongitude,
            Instant lastLocationUpdatedAt, BigDecimal ratingAvg, long completedJobs, long activeJobs,
            boolean active, Instant createdAt
    ) {}

    @RestController
    @RequestMapping("/api/technicians")
    @Tag(name = "Technicians")
    public static class TechnicianController {
        private final TechnicianService service;

        public TechnicianController(TechnicianService service) {
            this.service = service;
        }

        @GetMapping
        @PreAuthorize("hasAnyRole('COMPANY_OWNER','ADMIN','DISPATCHER')")
        public ApiResponse<PageResponse<TechnicianDto>> list(
                @RequestParam(required = false) String q,
                @RequestParam(required = false) String availability,
                @RequestParam(defaultValue = "0") int page,
                @RequestParam(defaultValue = "25") int size
        ) {
            return ApiResponse.ok(service.search(q, availability, page, size));
        }

        @GetMapping("/me")
        @PreAuthorize("hasRole('TECHNICIAN')")
        public ApiResponse<TechnicianDto> me() {
            return ApiResponse.ok(service.getMe());
        }

        @GetMapping("/{id}")
        @PreAuthorize("hasAnyRole('COMPANY_OWNER','ADMIN','DISPATCHER','TECHNICIAN')")
        public ApiResponse<TechnicianDto> get(@PathVariable UUID id) {
            return ApiResponse.ok(service.get(id));
        }

        @PostMapping
        @PreAuthorize("hasAnyRole('COMPANY_OWNER','ADMIN')")
        public ApiResponse<TechnicianDto> create(@Valid @RequestBody TechnicianRequest req) {
            return ApiResponse.ok("Technician added successfully.", service.create(req));
        }

        @PutMapping("/{id}")
        @PreAuthorize("hasAnyRole('COMPANY_OWNER','ADMIN')")
        public ApiResponse<TechnicianDto> update(@PathVariable UUID id, @Valid @RequestBody TechnicianRequest req) {
            return ApiResponse.ok("Technician updated successfully.", service.update(id, req));
        }

        @PatchMapping("/{id}/availability")
        @PreAuthorize("hasAnyRole('COMPANY_OWNER','ADMIN','DISPATCHER','TECHNICIAN')")
        public ApiResponse<TechnicianDto> availability(@PathVariable UUID id, @RequestBody AvailabilityUpdateRequest req) {
            return ApiResponse.ok("Availability updated.", service.updateAvailability(id, req.availabilityStatus(), req.workingStatus()));
        }

        @PatchMapping("/{id}/location-consent")
        @PreAuthorize("hasAnyRole('COMPANY_OWNER','ADMIN','TECHNICIAN')")
        public ApiResponse<TechnicianDto> consent(@PathVariable UUID id, @RequestParam boolean consent) {
            return ApiResponse.ok("Location tracking consent updated.", service.setLocationConsent(id, consent));
        }

        @PostMapping("/{id}/location")
        @PreAuthorize("hasRole('TECHNICIAN')")
        public ApiResponse<Void> updateLocation(@PathVariable UUID id, @RequestBody LocationUpdateRequest req) {
            service.recordLocation(id, req);
            return ApiResponse.message("Location updated.");
        }

        @PatchMapping("/{id}/status")
        @PreAuthorize("hasAnyRole('COMPANY_OWNER','ADMIN')")
        public ApiResponse<Void> status(@PathVariable UUID id, @RequestParam boolean active) {
            service.toggleActive(id, active);
            return ApiResponse.message(active ? "Technician activated." : "Technician deactivated.");
        }
    }
}
