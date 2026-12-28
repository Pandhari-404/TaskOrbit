package com.taskorbit.modules.review;

import com.taskorbit.common.ApiException;
import com.taskorbit.common.ApiResponse;
import com.taskorbit.domain.entity.*;
import com.taskorbit.domain.repository.*;
import com.taskorbit.security.AuthPrincipal;
import com.taskorbit.security.TenantContext;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.*;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.Instant;
import java.util.List;
import java.util.UUID;

@Service
public class ReviewService {

    private final ReviewRepository reviewRepository;
    private final JobRepository jobRepository;
    private final CustomerRepository customerRepository;
    private final TechnicianRepository technicianRepository;
    private final ServiceItemRepository serviceItemRepository;

    public ReviewService(
            ReviewRepository reviewRepository,
            JobRepository jobRepository,
            CustomerRepository customerRepository,
            TechnicianRepository technicianRepository,
            ServiceItemRepository serviceItemRepository
    ) {
        this.reviewRepository = reviewRepository;
        this.jobRepository = jobRepository;
        this.customerRepository = customerRepository;
        this.technicianRepository = technicianRepository;
        this.serviceItemRepository = serviceItemRepository;
    }

    public List<ReviewDto> list() {
        return reviewRepository.findByCompanyIdOrderByCreatedAtDesc(TenantContext.requireCompanyId())
                .stream().map(this::toDto).toList();
    }

    @Transactional
    public ReviewDto submit(CreateReviewRequest req) {
        UUID companyId = TenantContext.requireCompanyId();
        Job job = jobRepository.findByIdAndCompanyIdAndDeletedAtIsNull(req.jobId(), companyId)
                .orElseThrow(() -> ApiException.notFound("Job not found."));
        if (!"COMPLETED".equalsIgnoreCase(job.getStatus())) {
            throw ApiException.badRequest("Only completed service jobs can be reviewed.");
        }
        AuthPrincipal user = TenantContext.currentUser();
        if (user.hasRole("CUSTOMER") && !user.isStaff()) {
            UUID myCust = customerRepository.findByUserIdAndCompanyIdAndDeletedAtIsNull(user.userId(), companyId)
                    .map(Customer::getId).orElse(null);
            if (!job.getCustomerId().equals(myCust)) {
                throw ApiException.forbidden("Only the customer associated with this job may submit a review.");
            }
        }
        if (reviewRepository.findByJobId(job.getId()).isPresent()) {
            throw ApiException.conflict("A verified review has already been submitted for this job.");
        }

        Review r = new Review();
        r.setCompanyId(companyId);
        r.setJobId(job.getId());
        r.setCustomerId(job.getCustomerId());
        r.setTechnicianId(job.getTechnicianId());
        r.setServiceId(job.getServiceId());
        r.setOverallRating(req.overallRating());
        r.setTechnicianRating(req.technicianRating());
        r.setServiceRating(req.serviceRating());
        r.setComment(req.comment());
        r.setStatus("PUBLISHED");
        r = reviewRepository.save(r);

        if (job.getTechnicianId() != null) {
            List<Review> techReviews = reviewRepository.findByCompanyIdAndTechnicianIdOrderByCreatedAtDesc(companyId, job.getTechnicianId());
            double avg = techReviews.stream().mapToInt(Review::getTechnicianRating).average().orElse(0.0);
            technicianRepository.findById(job.getTechnicianId()).ifPresent(t -> {
                t.setRatingAvg(BigDecimal.valueOf(avg).setScale(2, RoundingMode.HALF_UP));
                technicianRepository.save(t);
            });
        }
        return toDto(r);
    }

    @Transactional
    public ReviewDto moderate(UUID id, ModerateRequest req) {
        Review r = reviewRepository.findByIdAndCompanyId(id, TenantContext.requireCompanyId())
                .orElseThrow(() -> ApiException.notFound("Review not found."));
        if (req.status() != null) r.setStatus(req.status().toUpperCase());
        if (req.adminResponse() != null) r.setAdminResponse(req.adminResponse());
        return toDto(reviewRepository.save(r));
    }

    private ReviewDto toDto(Review r) {
        String cust = customerRepository.findById(r.getCustomerId()).map(Customer::getFullName).orElse("Customer");
        String tech = r.getTechnicianId() != null ? technicianRepository.findById(r.getTechnicianId()).map(Technician::getFullName).orElse(null) : null;
        String svc = r.getServiceId() != null ? serviceItemRepository.findById(r.getServiceId()).map(ServiceItem::getName).orElse(null) : null;
        String jobCode = jobRepository.findById(r.getJobId()).map(Job::getJobCode).orElse("");
        return new ReviewDto(r.getId(), r.getJobId(), jobCode, cust, tech, svc,
                r.getOverallRating(), r.getTechnicianRating(), r.getServiceRating(),
                r.getComment(), r.getStatus(), r.getAdminResponse(), r.getCreatedAt());
    }

    public record CreateReviewRequest(
            @NotNull UUID jobId,
            @Min(1) @Max(5) int overallRating,
            @Min(1) @Max(5) int technicianRating,
            @Min(1) @Max(5) int serviceRating,
            String comment
    ) {}

    public record ModerateRequest(String status, String adminResponse) {}

    public record ReviewDto(
            UUID id, UUID jobId, String jobCode, String customerName, String technicianName,
            String serviceName, int overallRating, int technicianRating, int serviceRating,
            String comment, String status, String adminResponse, Instant createdAt
    ) {}

    @RestController
    @RequestMapping("/api/reviews")
    @Tag(name = "Reviews")
    public static class ReviewController {
        private final ReviewService service;

        public ReviewController(ReviewService service) {
            this.service = service;
        }

        @GetMapping
        public ApiResponse<List<ReviewDto>> list() {
            return ApiResponse.ok(service.list());
        }

        @PostMapping
        public ApiResponse<ReviewDto> submit(@Valid @RequestBody CreateReviewRequest req) {
            return ApiResponse.ok("Thank you! Your verified review has been submitted.", service.submit(req));
        }

        @PatchMapping("/{id}/moderate")
        @PreAuthorize("hasAnyRole('COMPANY_OWNER','ADMIN')")
        public ApiResponse<ReviewDto> moderate(@PathVariable UUID id, @RequestBody ModerateRequest req) {
            return ApiResponse.ok("Review updated.", service.moderate(id, req));
        }
    }
}
