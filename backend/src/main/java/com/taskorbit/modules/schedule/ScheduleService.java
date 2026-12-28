package com.taskorbit.modules.schedule;

import com.taskorbit.common.ApiException;
import com.taskorbit.common.ApiResponse;
import com.taskorbit.common.IstTime;
import com.taskorbit.domain.entity.Appointment;
import com.taskorbit.domain.entity.Customer;
import com.taskorbit.domain.entity.Technician;
import com.taskorbit.domain.repository.AppointmentRepository;
import com.taskorbit.domain.repository.CustomerRepository;
import com.taskorbit.domain.repository.TechnicianRepository;
import com.taskorbit.security.TenantContext;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.*;

import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;

@Service
public class ScheduleService {

    private final AppointmentRepository appointmentRepository;
    private final TechnicianRepository technicianRepository;
    private final CustomerRepository customerRepository;

    public ScheduleService(
            AppointmentRepository appointmentRepository,
            TechnicianRepository technicianRepository,
            CustomerRepository customerRepository
    ) {
        this.appointmentRepository = appointmentRepository;
        this.technicianRepository = technicianRepository;
        this.customerRepository = customerRepository;
    }

    public List<AppointmentDto> listRange(LocalDate startDate, LocalDate endDate, UUID technicianId) {
        UUID companyId = TenantContext.requireCompanyId();
        LocalDate s = startDate != null ? startDate : IstTime.today().withDayOfMonth(1);
        LocalDate e = endDate != null ? endDate : s.plusMonths(1);
        Instant startInstant = s.atStartOfDay(IstTime.IST).toInstant();
        Instant endInstant = e.plusDays(1).atStartOfDay(IstTime.IST).toInstant();
        return appointmentRepository.findByCompanyIdAndStartTimeBetweenOrderByStartTimeAsc(companyId, startInstant, endInstant)
                .stream()
                .filter(a -> technicianId == null || technicianId.equals(a.getTechnicianId()))
                .map(this::toDto)
                .toList();
    }

    @Transactional
    public AppointmentDto create(AppointmentRequest req) {
        UUID companyId = TenantContext.requireCompanyId();
        if (!req.endTime().isAfter(req.startTime())) {
            throw ApiException.badRequest("End time must be after start time.");
        }
        if (req.technicianId() != null) {
            var overlaps = appointmentRepository.findByCompanyIdAndTechnicianIdAndStartTimeLessThanAndEndTimeGreaterThan(
                    companyId, req.technicianId(), req.endTime(), req.startTime());
            if (!overlaps.isEmpty()) {
                throw ApiException.conflict("Technician already has a conflicting appointment during this slot.");
            }
        }
        Appointment a = new Appointment();
        a.setCompanyId(companyId);
        a.setJobId(req.jobId());
        a.setTechnicianId(req.technicianId());
        a.setCustomerId(req.customerId());
        a.setTitle(req.title().trim());
        a.setStartTime(req.startTime());
        a.setEndTime(req.endTime());
        a.setStatus("SCHEDULED");
        a.setNotes(req.notes());
        return toDto(appointmentRepository.save(a));
    }

    @Transactional
    public AppointmentDto reschedule(UUID id, RescheduleApptRequest req) {
        UUID companyId = TenantContext.requireCompanyId();
        Appointment a = appointmentRepository.findByIdAndCompanyId(id, companyId)
                .orElseThrow(() -> ApiException.notFound("Appointment not found."));
        if (!req.endTime().isAfter(req.startTime())) {
            throw ApiException.badRequest("End time must be after start time.");
        }
        UUID techId = req.technicianId() != null ? req.technicianId() : a.getTechnicianId();
        if (techId != null) {
            var overlaps = appointmentRepository.findByCompanyIdAndTechnicianIdAndStartTimeLessThanAndEndTimeGreaterThan(
                    companyId, techId, req.endTime(), req.startTime()).stream()
                    .filter(o -> !o.getId().equals(a.getId())).toList();
            if (!overlaps.isEmpty()) {
                throw ApiException.conflict("Rescheduling conflicts with an existing appointment for this technician.");
            }
        }
        a.setTechnicianId(techId);
        a.setStartTime(req.startTime());
        a.setEndTime(req.endTime());
        return toDto(appointmentRepository.save(a));
    }

    private AppointmentDto toDto(Appointment a) {
        String techName = a.getTechnicianId() != null
                ? technicianRepository.findById(a.getTechnicianId()).map(Technician::getFullName).orElse(null) : null;
        String custName = a.getCustomerId() != null
                ? customerRepository.findById(a.getCustomerId()).map(Customer::getFullName).orElse(null) : null;
        return new AppointmentDto(a.getId(), a.getJobId(), a.getTechnicianId(), techName,
                a.getCustomerId(), custName, a.getTitle(), a.getStartTime(), a.getEndTime(), a.getStatus(), a.getNotes());
    }

    public record AppointmentRequest(
            UUID jobId, UUID technicianId, UUID customerId, @NotBlank String title,
            @NotNull Instant startTime, @NotNull Instant endTime, String notes
    ) {}

    public record RescheduleApptRequest(@NotNull Instant startTime, @NotNull Instant endTime, UUID technicianId) {}

    public record AppointmentDto(
            UUID id, UUID jobId, UUID technicianId, String technicianName, UUID customerId, String customerName,
            String title, Instant startTime, Instant endTime, String status, String notes
    ) {}

    @RestController
    @RequestMapping("/api/appointments")
    @Tag(name = "Schedule & Appointments")
    public static class ScheduleController {
        private final ScheduleService service;

        public ScheduleController(ScheduleService service) {
            this.service = service;
        }

        @GetMapping
        public ApiResponse<List<AppointmentDto>> list(
                @RequestParam(required = false) LocalDate start,
                @RequestParam(required = false) LocalDate end,
                @RequestParam(required = false) UUID technicianId
        ) {
            return ApiResponse.ok(service.listRange(start, end, technicianId));
        }

        @PostMapping
        @PreAuthorize("hasAnyRole('COMPANY_OWNER','ADMIN','DISPATCHER')")
        public ApiResponse<AppointmentDto> create(@Valid @RequestBody AppointmentRequest req) {
            return ApiResponse.ok("Appointment scheduled.", service.create(req));
        }

        @PatchMapping("/{id}/reschedule")
        @PreAuthorize("hasAnyRole('COMPANY_OWNER','ADMIN','DISPATCHER')")
        public ApiResponse<AppointmentDto> reschedule(@PathVariable UUID id, @Valid @RequestBody RescheduleApptRequest req) {
            return ApiResponse.ok("Appointment rescheduled.", service.reschedule(id, req));
        }
    }
}
