package com.taskorbit.modules.job;

import com.taskorbit.common.ApiException;
import com.taskorbit.common.ApiResponse;
import com.taskorbit.common.IstTime;
import com.taskorbit.common.MoneyUtil;
import com.taskorbit.common.PageResponse;
import com.taskorbit.domain.entity.*;
import com.taskorbit.domain.repository.*;
import com.taskorbit.modules.audit.AuditService;
import com.taskorbit.modules.inventory.InventoryService;
import com.taskorbit.modules.notification.NotificationService;
import com.taskorbit.modules.subscription.SubscriptionService;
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
import java.time.LocalTime;
import java.time.ZonedDateTime;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

@Service
public class JobService {

    private static final List<String> INACTIVE_JOB_STATUSES = List.of("CANCELLED", "REJECTED", "COMPLETED");

    private final JobRepository jobRepository;
    private final CustomerRepository customerRepository;
    private final ServiceItemRepository serviceRepository;
    private final TechnicianRepository technicianRepository;
    private final JobAssignmentRepository assignmentRepository;
    private final JobStatusHistoryRepository historyRepository;
    private final JobNoteRepository noteRepository;
    private final JobAttachmentRepository attachmentRepository;
    private final JobMaterialRepository materialRepository;
    private final InventoryItemRepository inventoryItemRepository;
    private final InventoryService inventoryService;
    private final AppointmentRepository appointmentRepository;
    private final SubscriptionService subscriptionService;
    private final NotificationService notificationService;
    private final AuditService auditService;

    public JobService(
            JobRepository jobRepository,
            CustomerRepository customerRepository,
            ServiceItemRepository serviceRepository,
            TechnicianRepository technicianRepository,
            JobAssignmentRepository assignmentRepository,
            JobStatusHistoryRepository historyRepository,
            JobNoteRepository noteRepository,
            JobAttachmentRepository attachmentRepository,
            JobMaterialRepository materialRepository,
            InventoryItemRepository inventoryItemRepository,
            InventoryService inventoryService,
            AppointmentRepository appointmentRepository,
            SubscriptionService subscriptionService,
            NotificationService notificationService,
            AuditService auditService
    ) {
        this.jobRepository = jobRepository;
        this.customerRepository = customerRepository;
        this.serviceRepository = serviceRepository;
        this.technicianRepository = technicianRepository;
        this.assignmentRepository = assignmentRepository;
        this.historyRepository = historyRepository;
        this.noteRepository = noteRepository;
        this.attachmentRepository = attachmentRepository;
        this.materialRepository = materialRepository;
        this.inventoryItemRepository = inventoryItemRepository;
        this.inventoryService = inventoryService;
        this.appointmentRepository = appointmentRepository;
        this.subscriptionService = subscriptionService;
        this.notificationService = notificationService;
        this.auditService = auditService;
    }

    public PageResponse<JobDto> search(String status, String priority, UUID techId, UUID customerId,
                                       LocalDate date, boolean unassignedOnly, String q, int page, int size) {
        UUID companyId = TenantContext.requireCompanyId();
        AuthPrincipal user = TenantContext.currentUser();
        UUID effectiveTechId = techId;
        UUID effectiveCustomerId = customerId;
        if (user.hasRole("TECHNICIAN") && !user.isStaff()) {
            effectiveTechId = technicianRepository.findByUserIdAndCompanyIdAndDeletedAtIsNull(user.userId(), companyId)
                    .map(Technician::getId).orElse(null);
            if (effectiveTechId == null) {
                return PageResponse.of(List.of(), page, size, 0);
            }
        } else if (user.hasRole("CUSTOMER") && !user.isStaff()) {
            effectiveCustomerId = customerRepository.findByUserIdAndCompanyIdAndDeletedAtIsNull(user.userId(), companyId)
                    .map(Customer::getId).orElse(null);
            if (effectiveCustomerId == null) {
                return PageResponse.of(List.of(), page, size, 0);
            }
        }
        var res = jobRepository.search(
                companyId,
                emptyToNull(status, true),
                emptyToNull(priority, true),
                effectiveTechId,
                effectiveCustomerId,
                date,
                unassignedOnly,
                emptyToNull(q, false),
                PageRequest.of(page, size, Sort.by(Sort.Direction.DESC, "createdAt"))
        );
        return PageResponse.from(res, this::toDto);
    }

    public List<JobDto> myAssignedJobs() {
        UUID companyId = TenantContext.requireCompanyId();
        UUID userId = TenantContext.requireUserId();
        Technician tech = technicianRepository.findByUserIdAndCompanyIdAndDeletedAtIsNull(userId, companyId)
                .orElseThrow(() -> ApiException.notFound("Technician profile not linked to your account."));
        return jobRepository.findByCompanyIdAndTechnicianIdAndDeletedAtIsNullOrderByScheduledDateAscScheduledTimeAsc(companyId, tech.getId())
                .stream().map(this::toDto).toList();
    }

    public JobDetailDto getDetail(UUID id) {
        Job j = requireJob(id);
        enforceJobReadAccess(j);
        var history = historyRepository.findByCompanyIdAndJobIdOrderByCreatedAtAsc(j.getCompanyId(), j.getId())
                .stream().map(h -> new StatusHistoryDto(h.getId(), h.getFromStatus(), h.getToStatus(),
                        h.getChangedByName(), h.getNote(), h.getCreatedAt())).toList();
        var notes = noteRepository.findByCompanyIdAndJobIdOrderByCreatedAtDesc(j.getCompanyId(), j.getId())
                .stream().map(n -> new NoteDto(n.getId(), n.getAuthorName(), n.getNoteType(), n.getContent(), n.getCreatedAt())).toList();
        var attachments = attachmentRepository.findByCompanyIdAndJobIdOrderByCreatedAtDesc(j.getCompanyId(), j.getId())
                .stream().map(a -> new AttachmentDto(a.getId(), a.getFileId(), "/api/files/" + a.getFileId(),
                        a.getStage(), a.getCaption(), a.getCreatedAt())).toList();
        var materials = materialRepository.findByCompanyIdAndJobIdOrderByCreatedAtAsc(j.getCompanyId(), j.getId())
                .stream().map(m -> {
                    String name = inventoryItemRepository.findById(m.getItemId()).map(InventoryItem::getName).orElse("Material");
                    return new MaterialDto(m.getId(), m.getItemId(), name, m.getQuantity(), m.getUnitPrice(), m.getTotalPrice());
                }).toList();
        return new JobDetailDto(toDto(j), history, notes, attachments, materials);
    }

    @Transactional
    public JobDto create(JobCreateRequest req) {
        UUID companyId = TenantContext.requireCompanyId();
        subscriptionService.enforceMonthlyJobLimit(companyId);

        Customer customer = customerRepository.findByIdAndCompanyIdAndDeletedAtIsNull(req.customerId(), companyId)
                .orElseThrow(() -> ApiException.notFound("Customer not found."));
        ServiceItem service = serviceRepository.findByIdAndCompanyIdAndDeletedAtIsNull(req.serviceId(), companyId)
                .orElseThrow(() -> ApiException.notFound("Service not found."));

        Job j = new Job();
        j.setCompanyId(companyId);
        j.setJobCode(MoneyUtil.randomCode("JOB", 6));
        j.setBookingId(req.bookingId());
        j.setCustomerId(customer.getId());
        j.setServiceId(service.getId());
        j.setScheduledDate(req.scheduledDate());
        j.setScheduledTime(req.scheduledTime() != null ? req.scheduledTime() : "10:00");
        j.setDurationMinutes(req.durationMinutes() > 0 ? req.durationMinutes() : service.getEstimatedDurationMin());
        j.setPriority(req.priority() != null ? req.priority().toUpperCase() : "MEDIUM");
        j.setServiceAddress(req.serviceAddress() != null ? req.serviceAddress() : customer.getAddressLine());
        j.setCity(req.city() != null ? req.city() : customer.getCity());
        j.setState(req.state() != null ? req.state() : customer.getState());
        j.setPinCode(req.pinCode() != null ? req.pinCode() : customer.getPinCode());
        j.setLatitude(req.latitude() != null ? req.latitude() : customer.getLatitude());
        j.setLongitude(req.longitude() != null ? req.longitude() : customer.getLongitude());
        j.setProblemDescription(req.problemDescription());
        j.setEstimatedCost(req.estimatedCost() != null ? req.estimatedCost() : service.getBasePriceInr());
        j.setStatus("OPEN");
        j.setCreatedByUserId(TenantContext.requireUserId());
        j = jobRepository.save(j);

        recordHistory(j, null, "OPEN", "Job created");
        syncAppointment(j, service.getName());

        if (req.technicianId() != null) {
            j = assignInternal(j, req.technicianId(), "MANUAL", null, "Initial assignment");
        }
        auditService.log(companyId, "JOB_CREATED", "JOB", j.getId().toString(), "Created job " + j.getJobCode());
        notificationService.broadcastCompanyEvent(companyId, "JOB_CREATED", Map.of("jobId", j.getId(), "jobCode", j.getJobCode()));
        return toDto(j);
    }

    @Transactional
    public JobDto assign(UUID jobId, AssignRequest req) {
        Job j = requireJob(jobId);
        j = assignInternal(j, req.technicianId(), req.assignmentType() != null ? req.assignmentType() : "MANUAL",
                req.score(), req.notes());
        return toDto(j);
    }

    private Job assignInternal(Job j, UUID techId, String type, BigDecimal score, String notes) {
        UUID companyId = j.getCompanyId();
        Technician tech = technicianRepository.findByIdAndCompanyIdAndDeletedAtIsNull(techId, companyId)
                .orElseThrow(() -> ApiException.notFound("Technician not found."));

        // Prevent overlapping appointment for this technician
        checkSchedulingConflict(companyId, tech.getId(), j.getId(), j.getScheduledDate(), j.getScheduledTime(), j.getDurationMinutes());

        // Deactivate previous assignments
        assignmentRepository.findByCompanyIdAndJobIdAndActiveTrue(companyId, j.getId()).forEach(a -> {
            a.setActive(false);
            assignmentRepository.save(a);
        });

        JobAssignment assignment = new JobAssignment();
        assignment.setCompanyId(companyId);
        assignment.setJobId(j.getId());
        assignment.setTechnicianId(tech.getId());
        assignment.setAssignedByUserId(TenantContext.requireUserId());
        assignment.setAssignmentType(type.toUpperCase());
        assignment.setScore(score);
        assignment.setNotes(notes);
        assignmentRepository.save(assignment);

        String prev = j.getStatus();
        j.setTechnicianId(tech.getId());
        if ("OPEN".equals(prev) || "REJECTED".equals(prev)) {
            j.setStatus("ASSIGNED");
        }
        j = jobRepository.save(j);
        recordHistory(j, prev, j.getStatus(), "Assigned to " + tech.getFullName() + (notes != null ? " — " + notes : ""));

        String serviceName = serviceRepository.findById(j.getServiceId()).map(ServiceItem::getName).orElse("Service");
        syncAppointment(j, serviceName);

        if (tech.getUserId() != null) {
            notificationService.notifyUser(companyId, tech.getUserId(), "JOB_ASSIGNED",
                    "New Job Assigned: " + j.getJobCode(),
                    serviceName + " scheduled on " + j.getScheduledDate() + " at " + j.getScheduledTime() + " IST.",
                    "JOB", j.getId());
        }
        return j;
    }

    @Transactional
    public JobDto updateStatus(UUID jobId, JobStatusRequest req) {
        Job j = requireJob(jobId);
        enforceJobMutationAccess(j);
        String next = req.status().toUpperCase();
        if (!Set.of("OPEN", "ASSIGNED", "ACCEPTED", "TRAVELLING", "ARRIVED", "IN_PROGRESS", "COMPLETED", "CANCELLED", "REJECTED").contains(next)) {
            throw ApiException.badRequest("Invalid job status.");
        }
        String prev = j.getStatus();
        j.setStatus(next);
        Instant now = Instant.now();
        switch (next) {
            case "ACCEPTED" -> j.setAcceptedAt(now);
            case "IN_PROGRESS" -> {
                if (j.getStartedAt() == null) j.setStartedAt(now);
            }
            case "COMPLETED" -> {
                j.setCompletedAt(now);
                if (req.finalCost() != null) {
                    j.setFinalCost(req.finalCost());
                } else if (j.getFinalCost() == null) {
                    BigDecimal matTotal = materialRepository.findByCompanyIdAndJobIdOrderByCreatedAtAsc(j.getCompanyId(), j.getId())
                            .stream().map(JobMaterial::getTotalPrice).reduce(BigDecimal.ZERO, BigDecimal::add);
                    j.setFinalCost(MoneyUtil.round(j.getEstimatedCost().add(matTotal)));
                }
                if (req.completionSummary() != null) j.setCompletionSummary(req.completionSummary());
            }
            default -> {}
        }
        j = jobRepository.save(j);
        recordHistory(j, prev, next, req.note());

        // Update technician availability hint
        if (j.getTechnicianId() != null) {
            technicianRepository.findById(j.getTechnicianId()).ifPresent(tech -> {
                if (Set.of("TRAVELLING", "ARRIVED", "IN_PROGRESS").contains(next)) {
                    tech.setAvailabilityStatus("BUSY");
                } else if (Set.of("COMPLETED", "CANCELLED").contains(next)) {
                    tech.setAvailabilityStatus("AVAILABLE");
                }
                technicianRepository.save(tech);
            });
        }
        notificationService.broadcastCompanyEvent(j.getCompanyId(), "JOB_STATUS_CHANGED",
                Map.of("jobId", j.getId(), "jobCode", j.getJobCode(), "status", next));
        return toDto(j);
    }

    @Transactional
    public JobDto updatePriority(UUID jobId, String priority) {
        Job j = requireJob(jobId);
        if (!Set.of("LOW", "MEDIUM", "HIGH", "URGENT").contains(priority.toUpperCase())) {
            throw ApiException.badRequest("Invalid priority.");
        }
        j.setPriority(priority.toUpperCase());
        return toDto(jobRepository.save(j));
    }

    @Transactional
    public NoteDto addNote(UUID jobId, AddNoteRequest req) {
        Job j = requireJob(jobId);
        enforceJobMutationAccess(j);
        AuthPrincipal user = TenantContext.currentUser();
        JobNote n = new JobNote();
        n.setCompanyId(j.getCompanyId());
        n.setJobId(j.getId());
        n.setAuthorUserId(user.userId());
        n.setAuthorName(user.fullName());
        n.setNoteType(req.noteType() != null ? req.noteType().toUpperCase() : "WORK");
        n.setContent(req.content().trim());
        n = noteRepository.save(n);
        return new NoteDto(n.getId(), n.getAuthorName(), n.getNoteType(), n.getContent(), n.getCreatedAt());
    }

    @Transactional
    public AttachmentDto addAttachment(UUID jobId, AddAttachmentRequest req) {
        Job j = requireJob(jobId);
        enforceJobMutationAccess(j);
        JobAttachment a = new JobAttachment();
        a.setCompanyId(j.getCompanyId());
        a.setJobId(j.getId());
        a.setFileId(req.fileId());
        a.setStage(req.stage() != null ? req.stage().toUpperCase() : "BEFORE");
        a.setCaption(req.caption());
        a.setUploadedById(TenantContext.requireUserId());
        a = attachmentRepository.save(a);
        return new AttachmentDto(a.getId(), a.getFileId(), "/api/files/" + a.getFileId(), a.getStage(), a.getCaption(), a.getCreatedAt());
    }

    @Transactional
    public MaterialDto addMaterial(UUID jobId, AddMaterialRequest req) {
        Job j = requireJob(jobId);
        enforceJobMutationAccess(j);
        InventoryItem item = inventoryItemRepository.findByIdAndCompanyIdAndDeletedAtIsNull(req.itemId(), j.getCompanyId())
                .orElseThrow(() -> ApiException.notFound("Inventory item not found."));
        if (req.quantity().compareTo(BigDecimal.ZERO) <= 0) {
            throw ApiException.badRequest("Quantity must be greater than zero.");
        }
        // Transactional stock deduction
        inventoryService.adjustStockInternal(
                j.getCompanyId(), item.getId(), j.getId(), "JOB_USAGE",
                req.quantity().negate(), item.getPurchasePrice(), "Used on job " + j.getJobCode()
        );
        JobMaterial m = new JobMaterial();
        m.setCompanyId(j.getCompanyId());
        m.setJobId(j.getId());
        m.setItemId(item.getId());
        m.setQuantity(MoneyUtil.round(req.quantity()));
        m.setUnitPrice(MoneyUtil.round(item.getSellingPrice()));
        m.setTotalPrice(MoneyUtil.round(item.getSellingPrice().multiply(req.quantity())));
        m = materialRepository.save(m);
        return new MaterialDto(m.getId(), m.getItemId(), item.getName(), m.getQuantity(), m.getUnitPrice(), m.getTotalPrice());
    }

    private void checkSchedulingConflict(UUID companyId, UUID techId, UUID currentJobId, LocalDate date, String timeStr, int durationMin) {
        LocalTime start = parseTime(timeStr);
        LocalTime end = start.plusMinutes(durationMin);
        List<Job> sameDay = jobRepository.findByCompanyIdAndTechnicianIdAndScheduledDateAndStatusNotInAndDeletedAtIsNull(
                companyId, techId, date, INACTIVE_JOB_STATUSES);
        for (Job other : sameDay) {
            if (other.getId().equals(currentJobId)) continue;
            LocalTime oStart = parseTime(other.getScheduledTime());
            LocalTime oEnd = oStart.plusMinutes(other.getDurationMinutes());
            if (start.isBefore(oEnd) && end.isAfter(oStart)) {
                throw ApiException.conflict("Technician already has job " + other.getJobCode()
                        + " scheduled from " + oStart + " to " + oEnd + " IST on " + date + ".");
            }
        }
    }

    private void syncAppointment(Job j, String serviceName) {
        LocalTime start = parseTime(j.getScheduledTime());
        Instant startInstant = ZonedDateTime.of(j.getScheduledDate(), start, IstTime.IST).toInstant();
        Instant endInstant = startInstant.plusSeconds(j.getDurationMinutes() * 60L);
        var existing = appointmentRepository.findByCompanyIdAndJobId(j.getCompanyId(), j.getId());
        Appointment appt = existing.isEmpty() ? new Appointment() : existing.get(0);
        appt.setCompanyId(j.getCompanyId());
        appt.setJobId(j.getId());
        appt.setTechnicianId(j.getTechnicianId());
        appt.setCustomerId(j.getCustomerId());
        appt.setTitle(j.getJobCode() + " · " + serviceName);
        appt.setStartTime(startInstant);
        appt.setEndTime(endInstant);
        appt.setStatus(j.getStatus());
        appointmentRepository.save(appt);
    }

    private LocalTime parseTime(String timeStr) {
        try {
            if (timeStr != null && timeStr.length() >= 5) {
                return LocalTime.parse(timeStr.substring(0, 5));
            }
        } catch (Exception ignored) {}
        return LocalTime.of(10, 0);
    }

    private void recordHistory(Job j, String from, String to, String note) {
        AuthPrincipal user = TenantContext.currentUserOrNull();
        JobStatusHistory h = new JobStatusHistory();
        h.setCompanyId(j.getCompanyId());
        h.setJobId(j.getId());
        h.setFromStatus(from);
        h.setToStatus(to);
        h.setChangedByUserId(user != null ? user.userId() : null);
        h.setChangedByName(user != null ? user.fullName() : "System");
        h.setNote(note);
        historyRepository.save(h);
    }

    private Job requireJob(UUID id) {
        return jobRepository.findByIdAndCompanyIdAndDeletedAtIsNull(id, TenantContext.requireCompanyId())
                .orElseThrow(() -> ApiException.notFound("Job not found."));
    }

    private void enforceJobReadAccess(Job j) {
        AuthPrincipal user = TenantContext.currentUser();
        if (user.isStaff()) return;
        if (user.hasRole("TECHNICIAN")) {
            UUID myTechId = technicianRepository.findByUserIdAndCompanyIdAndDeletedAtIsNull(user.userId(), j.getCompanyId())
                    .map(Technician::getId).orElse(null);
            if (j.getTechnicianId() != null && j.getTechnicianId().equals(myTechId)) return;
        }
        if (user.hasRole("CUSTOMER")) {
            UUID myCustId = customerRepository.findByUserIdAndCompanyIdAndDeletedAtIsNull(user.userId(), j.getCompanyId())
                    .map(Customer::getId).orElse(null);
            if (j.getCustomerId().equals(myCustId)) return;
        }
        throw ApiException.forbidden("You do not have access to this job.");
    }

    private void enforceJobMutationAccess(Job j) {
        AuthPrincipal user = TenantContext.currentUser();
        if (user.isStaff()) return;
        if (user.hasRole("TECHNICIAN")) {
            UUID myTechId = technicianRepository.findByUserIdAndCompanyIdAndDeletedAtIsNull(user.userId(), j.getCompanyId())
                    .map(Technician::getId).orElse(null);
            if (j.getTechnicianId() != null && j.getTechnicianId().equals(myTechId)) return;
        }
        throw ApiException.forbidden("You cannot modify this job.");
    }

    private String emptyToNull(String val, boolean upper) {
        if (val == null || val.isBlank()) return null;
        return upper ? val.trim().toUpperCase() : val.trim();
    }

    public JobDto toDto(Job j) {
        Customer c = customerRepository.findById(j.getCustomerId()).orElse(null);
        ServiceItem s = serviceRepository.findById(j.getServiceId()).orElse(null);
        Technician t = j.getTechnicianId() != null ? technicianRepository.findById(j.getTechnicianId()).orElse(null) : null;
        return new JobDto(j.getId(), j.getJobCode(), j.getBookingId(), j.getCustomerId(),
                c != null ? c.getFullName() : "Customer", c != null ? c.getPhone() : "",
                j.getServiceId(), s != null ? s.getName() : "Service",
                j.getTechnicianId(), t != null ? t.getFullName() : null, t != null ? t.getPhone() : null,
                j.getScheduledDate(), j.getScheduledTime(), j.getDurationMinutes(), j.getPriority(),
                j.getServiceAddress(), j.getCity(), j.getState(), j.getPinCode(),
                j.getLatitude(), j.getLongitude(), j.getProblemDescription(), j.getStatus(),
                j.getEstimatedCost(), j.getFinalCost(), j.getCompletionSummary(),
                j.getAcceptedAt(), j.getStartedAt(), j.getCompletedAt(), j.getCreatedAt());
    }

    public record JobCreateRequest(
            UUID bookingId, @NotNull UUID customerId, @NotNull UUID serviceId, UUID technicianId,
            @NotNull LocalDate scheduledDate, String scheduledTime, int durationMinutes, String priority,
            String serviceAddress, String city, String state, String pinCode,
            Double latitude, Double longitude, String problemDescription, BigDecimal estimatedCost
    ) {}

    public record AssignRequest(@NotNull UUID technicianId, String assignmentType, BigDecimal score, String notes) {}
    public record JobStatusRequest(@NotBlank String status, String note, BigDecimal finalCost, String completionSummary) {}
    public record AddNoteRequest(String noteType, @NotBlank String content) {}
    public record AddAttachmentRequest(@NotNull UUID fileId, String stage, String caption) {}
    public record AddMaterialRequest(@NotNull UUID itemId, @NotNull BigDecimal quantity) {}

    public record StatusHistoryDto(UUID id, String fromStatus, String toStatus, String changedByName, String note, Instant createdAt) {}
    public record NoteDto(UUID id, String authorName, String noteType, String content, Instant createdAt) {}
    public record AttachmentDto(UUID id, UUID fileId, String downloadUrl, String stage, String caption, Instant createdAt) {}
    public record MaterialDto(UUID id, UUID itemId, String itemName, BigDecimal quantity, BigDecimal unitPrice, BigDecimal totalPrice) {}

    public record JobDto(
            UUID id, String jobCode, UUID bookingId, UUID customerId, String customerName, String customerPhone,
            UUID serviceId, String serviceName, UUID technicianId, String technicianName, String technicianPhone,
            LocalDate scheduledDate, String scheduledTime, int durationMinutes, String priority,
            String serviceAddress, String city, String state, String pinCode, Double latitude, Double longitude,
            String problemDescription, String status, BigDecimal estimatedCost, BigDecimal finalCost,
            String completionSummary, Instant acceptedAt, Instant startedAt, Instant completedAt, Instant createdAt
    ) {}

    public record JobDetailDto(
            JobDto job, List<StatusHistoryDto> history, List<NoteDto> notes,
            List<AttachmentDto> attachments, List<MaterialDto> materials
    ) {}

    @RestController
    @RequestMapping("/api/jobs")
    @Tag(name = "Jobs")
    public static class JobController {
        private final JobService service;

        public JobController(JobService service) {
            this.service = service;
        }

        @GetMapping
        public ApiResponse<PageResponse<JobDto>> list(
                @RequestParam(required = false) String status,
                @RequestParam(required = false) String priority,
                @RequestParam(required = false) UUID technicianId,
                @RequestParam(required = false) UUID customerId,
                @RequestParam(required = false) LocalDate date,
                @RequestParam(defaultValue = "false") boolean unassignedOnly,
                @RequestParam(required = false) String q,
                @RequestParam(defaultValue = "0") int page,
                @RequestParam(defaultValue = "20") int size
        ) {
            return ApiResponse.ok(service.search(status, priority, technicianId, customerId, date, unassignedOnly, q, page, size));
        }

        @GetMapping("/my")
        @PreAuthorize("hasRole('TECHNICIAN')")
        public ApiResponse<List<JobDto>> myJobs() {
            return ApiResponse.ok(service.myAssignedJobs());
        }

        @GetMapping("/{id}")
        public ApiResponse<JobDetailDto> detail(@PathVariable UUID id) {
            return ApiResponse.ok(service.getDetail(id));
        }

        @PostMapping
        @PreAuthorize("hasAnyRole('COMPANY_OWNER','ADMIN','DISPATCHER')")
        public ApiResponse<JobDto> create(@Valid @RequestBody JobCreateRequest req) {
            return ApiResponse.ok("Job created successfully.", service.create(req));
        }

        @PostMapping("/{id}/assign")
        @PreAuthorize("hasAnyRole('COMPANY_OWNER','ADMIN','DISPATCHER')")
        public ApiResponse<JobDto> assign(@PathVariable UUID id, @Valid @RequestBody AssignRequest req) {
            return ApiResponse.ok("Technician assigned.", service.assign(id, req));
        }

        @PatchMapping("/{id}/status")
        @PreAuthorize("hasAnyRole('COMPANY_OWNER','ADMIN','DISPATCHER','TECHNICIAN')")
        public ApiResponse<JobDto> status(@PathVariable UUID id, @Valid @RequestBody JobStatusRequest req) {
            return ApiResponse.ok("Job status updated.", service.updateStatus(id, req));
        }

        @PatchMapping("/{id}/priority")
        @PreAuthorize("hasAnyRole('COMPANY_OWNER','ADMIN','DISPATCHER')")
        public ApiResponse<JobDto> priority(@PathVariable UUID id, @RequestParam String priority) {
            return ApiResponse.ok("Job priority updated.", service.updatePriority(id, priority));
        }

        @PostMapping("/{id}/notes")
        @PreAuthorize("hasAnyRole('COMPANY_OWNER','ADMIN','DISPATCHER','TECHNICIAN')")
        public ApiResponse<NoteDto> addNote(@PathVariable UUID id, @Valid @RequestBody AddNoteRequest req) {
            return ApiResponse.ok("Note added.", service.addNote(id, req));
        }

        @PostMapping("/{id}/attachments")
        @PreAuthorize("hasAnyRole('COMPANY_OWNER','ADMIN','DISPATCHER','TECHNICIAN')")
        public ApiResponse<AttachmentDto> addAttachment(@PathVariable UUID id, @Valid @RequestBody AddAttachmentRequest req) {
            return ApiResponse.ok("Photo attached to job.", service.addAttachment(id, req));
        }

        @PostMapping("/{id}/materials")
        @PreAuthorize("hasAnyRole('COMPANY_OWNER','ADMIN','DISPATCHER','TECHNICIAN')")
        public ApiResponse<MaterialDto> addMaterial(@PathVariable UUID id, @Valid @RequestBody AddMaterialRequest req) {
            return ApiResponse.ok("Material recorded and deducted from inventory.", service.addMaterial(id, req));
        }
    }
}
