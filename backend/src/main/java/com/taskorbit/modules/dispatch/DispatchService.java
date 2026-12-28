package com.taskorbit.modules.dispatch;

import com.taskorbit.common.ApiException;
import com.taskorbit.common.ApiResponse;
import com.taskorbit.common.IstTime;
import com.taskorbit.domain.entity.Job;
import com.taskorbit.domain.entity.ServiceItem;
import com.taskorbit.domain.entity.Technician;
import com.taskorbit.domain.entity.TechnicianSkill;
import com.taskorbit.domain.repository.JobRepository;
import com.taskorbit.domain.repository.ServiceItemRepository;
import com.taskorbit.domain.repository.TechnicianRepository;
import com.taskorbit.domain.repository.TechnicianSkillRepository;
import com.taskorbit.modules.job.JobService;
import com.taskorbit.modules.technician.TechnicianService;
import com.taskorbit.security.TenantContext;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.stereotype.Service;
import org.springframework.web.bind.annotation.*;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDate;
import java.util.Comparator;
import java.util.List;
import java.util.UUID;

@Service
public class DispatchService {

    private final JobRepository jobRepository;
    private final TechnicianRepository technicianRepository;
    private final TechnicianSkillRepository skillRepository;
    private final ServiceItemRepository serviceRepository;
    private final JobService jobService;
    private final TechnicianService technicianService;

    public DispatchService(
            JobRepository jobRepository,
            TechnicianRepository technicianRepository,
            TechnicianSkillRepository skillRepository,
            ServiceItemRepository serviceRepository,
            JobService jobService,
            TechnicianService technicianService
    ) {
        this.jobRepository = jobRepository;
        this.technicianRepository = technicianRepository;
        this.skillRepository = skillRepository;
        this.serviceRepository = serviceRepository;
        this.jobService = jobService;
        this.technicianService = technicianService;
    }

    public DispatchBoardDto getBoard(LocalDate date, String pinCode) {
        UUID companyId = TenantContext.requireCompanyId();
        LocalDate target = date != null ? date : IstTime.today();
        List<Job> jobs = jobRepository.findByCompanyIdAndScheduledDateAndDeletedAtIsNull(companyId, target);
        if (pinCode != null && !pinCode.isBlank()) {
            jobs = jobs.stream().filter(j -> pinCode.trim().equals(j.getPinCode())).toList();
        }
        List<JobService.JobDto> unassigned = jobs.stream().filter(j -> j.getTechnicianId() == null)
                .map(jobService::toDto).toList();
        List<JobService.JobDto> assigned = jobs.stream().filter(j -> j.getTechnicianId() != null)
                .map(jobService::toDto).toList();
        List<TechnicianService.TechnicianDto> techs = technicianRepository
                .findByCompanyIdAndActiveTrueAndDeletedAtIsNull(companyId)
                .stream().map(technicianService::toDto).toList();
        return new DispatchBoardDto(target, unassigned, assigned, techs);
    }

    public List<SmartSuggestionDto> suggestTechnicians(UUID jobId) {
        UUID companyId = TenantContext.requireCompanyId();
        Job job = jobRepository.findByIdAndCompanyIdAndDeletedAtIsNull(jobId, companyId)
                .orElseThrow(() -> ApiException.notFound("Job not found."));
        ServiceItem service = serviceRepository.findById(job.getServiceId()).orElse(null);
        String serviceName = service != null ? service.getName().toLowerCase() : "";

        List<Technician> techs = technicianRepository.findByCompanyIdAndActiveTrueAndDeletedAtIsNull(companyId);
        return techs.stream().map(t -> {
            double score = 0;
            StringBuilder reasons = new StringBuilder();

            // Skill match (up to 35 points)
            List<String> skills = skillRepository.findByCompanyIdAndTechnicianId(companyId, t.getId())
                    .stream().map(TechnicianSkill::getSkillName).toList();
            boolean skillMatch = skills.stream().anyMatch(sk -> serviceName.contains(sk.toLowerCase()) || sk.toLowerCase().contains(serviceName.split(" ")[0]));
            if (skillMatch) {
                score += 35;
                reasons.append("Skill match; ");
            }

            // Availability (up to 25 points)
            if ("AVAILABLE".equalsIgnoreCase(t.getAvailabilityStatus())) {
                score += 25;
                reasons.append("Available now; ");
            } else if ("BUSY".equalsIgnoreCase(t.getAvailabilityStatus())) {
                score += 8;
            }

            // Workload balance (up to 20 points)
            long loadToday = jobRepository.countByCompanyIdAndTechnicianIdAndScheduledDateAndStatusNotInAndDeletedAtIsNull(
                    companyId, t.getId(), job.getScheduledDate(), List.of("CANCELLED", "REJECTED", "COMPLETED"));
            score += Math.max(0, 20 - (loadToday * 5));
            reasons.append(loadToday).append(" active job(s) today; ");

            // Service PIN match (up to 15 points)
            if (t.getPinCodesServed() != null && t.getPinCodesServed().contains(job.getPinCode())) {
                score += 15;
                reasons.append("Serves PIN ").append(job.getPinCode()).append("; ");
            }

            // Distance bonus if both have consent/coords (up to 5 points)
            Double distanceKm = null;
            if (t.isLocationTrackingConsent() && t.getLastLatitude() != null && t.getLastLongitude() != null
                    && job.getLatitude() != null && job.getLongitude() != null) {
                distanceKm = haversineKm(t.getLastLatitude(), t.getLastLongitude(), job.getLatitude(), job.getLongitude());
                score += Math.max(0, 5 - (distanceKm / 5.0));
                reasons.append(String.format("%.1f km away; ", distanceKm));
            }

            BigDecimal rounded = BigDecimal.valueOf(Math.min(100, score)).setScale(1, RoundingMode.HALF_UP);
            return new SmartSuggestionDto(t.getId(), t.getFullName(), t.getPhone(), t.getAvailabilityStatus(),
                    skills, loadToday, distanceKm, rounded, reasons.toString().trim());
        }).sorted(Comparator.comparing(SmartSuggestionDto::score).reversed()).toList();
    }

    private double haversineKm(double lat1, double lon1, double lat2, double lon2) {
        double r = 6371.0;
        double dLat = Math.toRadians(lat2 - lat1);
        double dLon = Math.toRadians(lon2 - lon1);
        double a = Math.sin(dLat / 2) * Math.sin(dLat / 2)
                + Math.cos(Math.toRadians(lat1)) * Math.cos(Math.toRadians(lat2))
                * Math.sin(dLon / 2) * Math.sin(dLon / 2);
        return r * 2 * Math.atan2(Math.sqrt(a), Math.sqrt(1 - a));
    }

    public record DispatchBoardDto(
            LocalDate date,
            List<JobService.JobDto> unassignedJobs,
            List<JobService.JobDto> assignedJobs,
            List<TechnicianService.TechnicianDto> technicians
    ) {}

    public record SmartSuggestionDto(
            UUID technicianId, String technicianName, String phone, String availabilityStatus,
            List<String> skills, long activeJobsToday, Double distanceKm, BigDecimal score, String reasons
    ) {}

    @RestController
    @RequestMapping("/api/dispatch")
    @PreAuthorize("hasAnyRole('COMPANY_OWNER','ADMIN','DISPATCHER')")
    @Tag(name = "Dispatch Center")
    public static class DispatchController {
        private final DispatchService service;

        public DispatchController(DispatchService service) {
            this.service = service;
        }

        @GetMapping("/board")
        public ApiResponse<DispatchBoardDto> board(
                @RequestParam(required = false) LocalDate date,
                @RequestParam(required = false) String pinCode
        ) {
            return ApiResponse.ok(service.getBoard(date, pinCode));
        }

        @GetMapping("/jobs/{jobId}/suggestions")
        public ApiResponse<List<SmartSuggestionDto>> suggestions(@PathVariable UUID jobId) {
            return ApiResponse.ok(service.suggestTechnicians(jobId));
        }
    }
}
