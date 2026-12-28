package com.taskorbit.modules.booking;

import com.taskorbit.common.ApiException;
import com.taskorbit.common.ApiResponse;
import com.taskorbit.common.MoneyUtil;
import com.taskorbit.common.PageResponse;
import com.taskorbit.domain.entity.*;
import com.taskorbit.domain.repository.*;
import com.taskorbit.modules.audit.AuditService;
import com.taskorbit.modules.job.JobService;
import com.taskorbit.modules.notification.NotificationService;
import com.taskorbit.security.AuthPrincipal;
import com.taskorbit.security.TenantContext;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.security.access.prepost.PreAuthorize;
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
public class BookingService {

    private final BookingRepository bookingRepository;
    private final CustomerRepository customerRepository;
    private final ServiceItemRepository serviceRepository;
    private final CompanyHolidayRepository holidayRepository;
    private final BookingAttachmentRepository attachmentRepository;
    private final JobService jobService;
    private final NotificationService notificationService;
    private final AuditService auditService;

    public BookingService(
            BookingRepository bookingRepository,
            CustomerRepository customerRepository,
            ServiceItemRepository serviceRepository,
            CompanyHolidayRepository holidayRepository,
            BookingAttachmentRepository attachmentRepository,
            JobService jobService,
            NotificationService notificationService,
            AuditService auditService
    ) {
        this.bookingRepository = bookingRepository;
        this.customerRepository = customerRepository;
        this.serviceRepository = serviceRepository;
        this.holidayRepository = holidayRepository;
        this.attachmentRepository = attachmentRepository;
        this.jobService = jobService;
        this.notificationService = notificationService;
        this.auditService = auditService;
    }

    public PageResponse<BookingDto> search(String status, UUID customerId, LocalDate date, String q, int page, int size) {
        UUID companyId = TenantContext.requireCompanyId();
        AuthPrincipal user = TenantContext.currentUser();
        UUID effectiveCustomerId = customerId;
        if (user.hasRole("CUSTOMER") && !user.isStaff()) {
            effectiveCustomerId = customerRepository.findByUserIdAndCompanyIdAndDeletedAtIsNull(user.userId(), companyId)
                    .map(Customer::getId)
                    .orElseThrow(() -> ApiException.notFound("Customer profile not found."));
        }
        String st = (status != null && !status.isBlank()) ? status.toUpperCase() : null;
        String query = (q != null && !q.isBlank()) ? q.trim() : null;
        var res = bookingRepository.search(companyId, st, effectiveCustomerId, date, query,
                PageRequest.of(page, size, Sort.by(Sort.Direction.DESC, "createdAt")));
        return PageResponse.from(res, this::toDto);
    }

    public BookingDto get(UUID id) {
        Booking b = requireBooking(id);
        enforceCustomerOwnership(b);
        return toDto(b);
    }

    @Transactional
    public BookingDto create(BookingRequest req) {
        UUID companyId = TenantContext.requireCompanyId();
        AuthPrincipal user = TenantContext.currentUser();
        UUID customerId = req.customerId();
        if (user.hasRole("CUSTOMER") && !user.isStaff()) {
            customerId = customerRepository.findByUserIdAndCompanyIdAndDeletedAtIsNull(user.userId(), companyId)
                    .map(Customer::getId)
                    .orElseThrow(() -> ApiException.notFound("Customer profile not found."));
        }
        if (customerId == null) {
            throw ApiException.badRequest("Customer is required.");
        }
        Customer customer = customerRepository.findByIdAndCompanyIdAndDeletedAtIsNull(customerId, companyId)
                .orElseThrow(() -> ApiException.notFound("Customer not found."));
        ServiceItem service = serviceRepository.findByIdAndCompanyIdAndDeletedAtIsNull(req.serviceId(), companyId)
                .orElseThrow(() -> ApiException.notFound("Service not found."));

        if (holidayRepository.existsByCompanyIdAndHolidayDate(companyId, req.scheduledDate())) {
            throw ApiException.badRequest("The selected date is a company holiday. Please pick another date.");
        }

        Booking b = new Booking();
        b.setCompanyId(companyId);
        b.setBookingRef(MoneyUtil.randomCode("BK", 6));
        b.setCustomerId(customer.getId());
        b.setServiceId(service.getId());
        b.setScheduledDate(req.scheduledDate());
        b.setPreferredTimeSlot(req.preferredTimeSlot().trim());
        b.setServiceAddress(req.serviceAddress() != null && !req.serviceAddress().isBlank()
                ? req.serviceAddress().trim() : customer.getAddressLine());
        b.setCity(req.city() != null && !req.city().isBlank() ? req.city().trim() : customer.getCity());
        b.setState(req.state() != null && !req.state().isBlank() ? req.state().trim() : customer.getState());
        b.setPinCode(req.pinCode() != null && !req.pinCode().isBlank() ? req.pinCode().trim() : customer.getPinCode());
        b.setLatitude(req.latitude() != null ? req.latitude() : customer.getLatitude());
        b.setLongitude(req.longitude() != null ? req.longitude() : customer.getLongitude());
        b.setProblemDescription(req.problemDescription());
        b.setEstimatedAmount(service.getBasePriceInr());
        b.setStatus("PENDING");
        b.setSource(user.hasRole("CUSTOMER") && !user.isStaff() ? "CUSTOMER_PORTAL" : "ADMIN_DESK");
        b.setCreatedByUserId(user.userId());
        b = bookingRepository.save(b);

        if (req.attachmentFileIds() != null) {
            for (UUID fileId : req.attachmentFileIds()) {
                BookingAttachment ba = new BookingAttachment();
                ba.setCompanyId(companyId);
                ba.setBookingId(b.getId());
                ba.setFileId(fileId);
                ba.setCaption("Issue photo");
                attachmentRepository.save(ba);
            }
        }

        notificationService.broadcastCompanyEvent(companyId, "BOOKING_CREATED", MapOfBooking(b));
        auditService.log(companyId, "BOOKING_CREATED", "BOOKING", b.getId().toString(),
                "Created booking " + b.getBookingRef());
        return toDto(b);
    }

    @Transactional
    public BookingDto updateStatus(UUID id, StatusUpdateRequest req) {
        Booking b = requireBooking(id);
        enforceCustomerOwnership(b);
        String next = req.status().toUpperCase();
        if (!Set.of("PENDING", "CONFIRMED", "ASSIGNED", "IN_PROGRESS", "COMPLETED", "CANCELLED", "REJECTED").contains(next)) {
            throw ApiException.badRequest("Invalid booking status.");
        }
        AuthPrincipal user = TenantContext.currentUser();
        if (!user.isStaff() && !next.equals("CANCELLED")) {
            throw ApiException.forbidden("Customers may only cancel their own bookings.");
        }
        b.setStatus(next);
        if (req.reason() != null) b.setRejectionReason(req.reason());
        b = bookingRepository.save(b);
        auditService.log(b.getCompanyId(), "BOOKING_STATUS_CHANGED", "BOOKING", b.getId().toString(),
                b.getBookingRef() + " -> " + next);
        return toDto(b);
    }

    @Transactional
    public BookingDto reschedule(UUID id, RescheduleRequest req) {
        Booking b = requireBooking(id);
        if (holidayRepository.existsByCompanyIdAndHolidayDate(b.getCompanyId(), req.scheduledDate())) {
            throw ApiException.badRequest("The selected date is a company holiday.");
        }
        b.setScheduledDate(req.scheduledDate());
        b.setPreferredTimeSlot(req.preferredTimeSlot().trim());
        b = bookingRepository.save(b);
        auditService.log(b.getCompanyId(), "BOOKING_RESCHEDULED", "BOOKING", b.getId().toString(),
                "Rescheduled to " + req.scheduledDate() + " " + req.preferredTimeSlot());
        return toDto(b);
    }

    @Transactional
    public JobService.JobDto convertToJob(UUID bookingId, ConvertToJobRequest req) {
        Booking b = requireBooking(bookingId);
        if (Set.of("CANCELLED", "REJECTED").contains(b.getStatus())) {
            throw ApiException.badRequest("Cannot convert a cancelled or rejected booking into a job.");
        }
        ServiceItem svc = serviceRepository.findById(b.getServiceId()).orElse(null);
        String timeStr = (req != null && req.scheduledTime() != null && !req.scheduledTime().isBlank())
                ? req.scheduledTime()
                : extractStartTime(b.getPreferredTimeSlot());
        var jobReq = new JobService.JobCreateRequest(
                b.getId(), b.getCustomerId(), b.getServiceId(),
                req != null ? req.technicianId() : null,
                b.getScheduledDate(), timeStr,
                svc != null ? svc.getEstimatedDurationMin() : 60,
                req != null && req.priority() != null ? req.priority() : "MEDIUM",
                b.getServiceAddress(), b.getCity(), b.getState(), b.getPinCode(),
                b.getLatitude(), b.getLongitude(), b.getProblemDescription(), b.getEstimatedAmount()
        );
        JobService.JobDto job = jobService.create(jobReq);
        b.setStatus(job.technicianId() != null ? "ASSIGNED" : "CONFIRMED");
        bookingRepository.save(b);
        return job;
    }

    private String extractStartTime(String slot) {
        if (slot == null || slot.isBlank()) return "10:00";
        if (slot.contains(":")) return slot.substring(0, Math.min(5, slot.length())).trim();
        return "10:00";
    }

    private Booking requireBooking(UUID id) {
        return bookingRepository.findByIdAndCompanyIdAndDeletedAtIsNull(id, TenantContext.requireCompanyId())
                .orElseThrow(() -> ApiException.notFound("Booking not found."));
    }

    private void enforceCustomerOwnership(Booking b) {
        AuthPrincipal user = TenantContext.currentUser();
        if (user.hasRole("CUSTOMER") && !user.isStaff()) {
            UUID myCustomerId = customerRepository.findByUserIdAndCompanyIdAndDeletedAtIsNull(user.userId(), b.getCompanyId())
                    .map(Customer::getId).orElse(null);
            if (!b.getCustomerId().equals(myCustomerId)) {
                throw ApiException.forbidden("You can only access your own bookings.");
            }
        }
    }

    private java.util.Map<String, Object> MapOfBooking(Booking b) {
        return java.util.Map.of("id", b.getId(), "bookingRef", b.getBookingRef(), "status", b.getStatus());
    }

    public BookingDto toDto(Booking b) {
        String customerName = customerRepository.findById(b.getCustomerId()).map(Customer::getFullName).orElse("Customer");
        String customerPhone = customerRepository.findById(b.getCustomerId()).map(Customer::getPhone).orElse("");
        String serviceName = serviceRepository.findById(b.getServiceId()).map(ServiceItem::getName).orElse("Service");
        var attachIds = attachmentRepository.findByCompanyIdAndBookingId(b.getCompanyId(), b.getId())
                .stream().map(BookingAttachment::getFileId).toList();
        return new BookingDto(b.getId(), b.getBookingRef(), b.getCustomerId(), customerName, customerPhone,
                b.getServiceId(), serviceName, b.getScheduledDate(), b.getPreferredTimeSlot(),
                b.getServiceAddress(), b.getCity(), b.getState(), b.getPinCode(),
                b.getLatitude(), b.getLongitude(), b.getProblemDescription(), b.getEstimatedAmount(),
                b.getStatus(), b.getRejectionReason(), b.getSource(), attachIds, b.getCreatedAt());
    }

    public record BookingRequest(
            UUID customerId,
            @NotNull UUID serviceId,
            @NotNull LocalDate scheduledDate,
            @NotBlank String preferredTimeSlot,
            String serviceAddress,
            String city,
            String state,
            String pinCode,
            Double latitude,
            Double longitude,
            String problemDescription,
            List<UUID> attachmentFileIds
    ) {}

    public record StatusUpdateRequest(@NotBlank String status, String reason) {}
    public record RescheduleRequest(@NotNull LocalDate scheduledDate, @NotBlank String preferredTimeSlot) {}
    public record ConvertToJobRequest(UUID technicianId, String scheduledTime, String priority) {}

    public record BookingDto(
            UUID id, String bookingRef, UUID customerId, String customerName, String customerPhone,
            UUID serviceId, String serviceName, LocalDate scheduledDate, String preferredTimeSlot,
            String serviceAddress, String city, String state, String pinCode,
            Double latitude, Double longitude, String problemDescription, BigDecimal estimatedAmount,
            String status, String rejectionReason, String source, List<UUID> attachmentFileIds, Instant createdAt
    ) {}

    @RestController
    @RequestMapping("/api/bookings")
    @Tag(name = "Bookings")
    public static class BookingController {
        private final BookingService service;

        public BookingController(BookingService service) {
            this.service = service;
        }

        @GetMapping
        public ApiResponse<PageResponse<BookingDto>> list(
                @RequestParam(required = false) String status,
                @RequestParam(required = false) UUID customerId,
                @RequestParam(required = false) LocalDate date,
                @RequestParam(required = false) String q,
                @RequestParam(defaultValue = "0") int page,
                @RequestParam(defaultValue = "20") int size
        ) {
            return ApiResponse.ok(service.search(status, customerId, date, q, page, size));
        }

        @GetMapping("/{id}")
        public ApiResponse<BookingDto> get(@PathVariable UUID id) {
            return ApiResponse.ok(service.get(id));
        }

        @PostMapping
        public ApiResponse<BookingDto> create(@Valid @RequestBody BookingRequest req) {
            return ApiResponse.ok("Booking submitted successfully.", service.create(req));
        }

        @PatchMapping("/{id}/status")
        public ApiResponse<BookingDto> updateStatus(@PathVariable UUID id, @Valid @RequestBody StatusUpdateRequest req) {
            return ApiResponse.ok("Booking status updated.", service.updateStatus(id, req));
        }

        @PatchMapping("/{id}/reschedule")
        @PreAuthorize("hasAnyRole('COMPANY_OWNER','ADMIN','DISPATCHER')")
        public ApiResponse<BookingDto> reschedule(@PathVariable UUID id, @Valid @RequestBody RescheduleRequest req) {
            return ApiResponse.ok("Booking rescheduled.", service.reschedule(id, req));
        }

        @PostMapping("/{id}/convert-to-job")
        @PreAuthorize("hasAnyRole('COMPANY_OWNER','ADMIN','DISPATCHER')")
        public ApiResponse<JobService.JobDto> convert(@PathVariable UUID id, @RequestBody(required = false) ConvertToJobRequest req) {
            return ApiResponse.ok("Booking converted to service job.", service.convertToJob(id, req));
        }
    }
}
