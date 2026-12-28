package com.taskorbit.modules.customer;

import com.taskorbit.common.ApiException;
import com.taskorbit.common.ApiResponse;
import com.taskorbit.common.PageResponse;
import com.taskorbit.domain.entity.*;
import com.taskorbit.domain.repository.*;
import com.taskorbit.modules.audit.AuditService;
import com.taskorbit.modules.subscription.SubscriptionService;
import com.taskorbit.security.TenantContext;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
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
import java.util.UUID;

@Service
public class CustomerService {

    private final CustomerRepository customerRepository;
    private final BookingRepository bookingRepository;
    private final JobRepository jobRepository;
    private final InvoiceRepository invoiceRepository;
    private final PaymentRepository paymentRepository;
    private final ReviewRepository reviewRepository;
    private final ServiceItemRepository serviceItemRepository;
    private final SubscriptionService subscriptionService;
    private final AuditService auditService;

    public CustomerService(
            CustomerRepository customerRepository,
            BookingRepository bookingRepository,
            JobRepository jobRepository,
            InvoiceRepository invoiceRepository,
            PaymentRepository paymentRepository,
            ReviewRepository reviewRepository,
            ServiceItemRepository serviceItemRepository,
            SubscriptionService subscriptionService,
            AuditService auditService
    ) {
        this.customerRepository = customerRepository;
        this.bookingRepository = bookingRepository;
        this.jobRepository = jobRepository;
        this.invoiceRepository = invoiceRepository;
        this.paymentRepository = paymentRepository;
        this.reviewRepository = reviewRepository;
        this.serviceItemRepository = serviceItemRepository;
        this.subscriptionService = subscriptionService;
        this.auditService = auditService;
    }

    public PageResponse<CustomerDto> search(String q, String type, Boolean active, int page, int size) {
        UUID companyId = TenantContext.requireCompanyId();
        String query = (q != null && !q.isBlank()) ? q.trim() : null;
        String t = (type != null && !type.isBlank()) ? type.toUpperCase() : null;
        var result = customerRepository.search(companyId, query, t, active,
                PageRequest.of(page, size, Sort.by(Sort.Direction.DESC, "createdAt")));
        return PageResponse.from(result, CustomerDto::from);
    }

    public CustomerDto get(UUID id) {
        return CustomerDto.from(requireCustomer(id));
    }

    public CustomerDetailDto getDetail(UUID id) {
        UUID companyId = TenantContext.requireCompanyId();
        Customer c = requireCustomer(id);
        var jobs = jobRepository.findByCompanyIdAndCustomerIdAndDeletedAtIsNullOrderByCreatedAtDesc(companyId, id)
                .stream().map(j -> new JobBrief(j.getId(), j.getJobCode(),
                        serviceItemRepository.findById(j.getServiceId()).map(ServiceItem::getName).orElse("Service"),
                        j.getScheduledDate(), j.getStatus(),
                        j.getFinalCost() != null ? j.getFinalCost() : j.getEstimatedCost())).toList();
        var invoices = invoiceRepository.findByCompanyIdAndCustomerIdOrderByCreatedAtDesc(companyId, id)
                .stream().map(i -> new InvoiceBrief(i.getId(), i.getInvoiceNumber(), i.getInvoiceDate(),
                        i.getTotalAmount(), i.getPaidAmount(), i.getBalanceAmount(), i.getStatus())).toList();
        var payments = paymentRepository.findByCompanyIdAndCustomerIdOrderByCreatedAtDesc(companyId, id)
                .stream().map(p -> new PaymentBrief(p.getId(), p.getReceiptNumber(), p.getAmountInr(),
                        p.getPaymentMethod(), p.getStatus(), p.getPaidAt())).toList();
        var reviews = reviewRepository.findByCompanyIdAndCustomerIdOrderByCreatedAtDesc(companyId, id)
                .stream().map(r -> new ReviewBrief(r.getId(), r.getOverallRating(), r.getComment(), r.getCreatedAt())).toList();
        long bookingCount = bookingRepository.findByCompanyIdAndCustomerIdAndDeletedAtIsNullOrderByCreatedAtDesc(companyId, id).size();
        return new CustomerDetailDto(CustomerDto.from(c), bookingCount, jobs, invoices, payments, reviews);
    }

    @Transactional
    public CustomerDto create(CustomerRequest req) {
        UUID companyId = TenantContext.requireCompanyId();
        subscriptionService.enforceCustomerLimit(companyId);
        Customer c = new Customer();
        c.setCompanyId(companyId);
        apply(c, req);
        c = customerRepository.save(c);
        auditService.log(companyId, "CUSTOMER_CREATED", "CUSTOMER", c.getId().toString(), "Created customer " + c.getFullName());
        return CustomerDto.from(c);
    }

    @Transactional
    public CustomerDto update(UUID id, CustomerRequest req) {
        Customer c = requireCustomer(id);
        apply(c, req);
        c = customerRepository.save(c);
        auditService.log(c.getCompanyId(), "CUSTOMER_UPDATED", "CUSTOMER", c.getId().toString(), "Updated customer " + c.getFullName());
        return CustomerDto.from(c);
    }

    @Transactional
    public void deactivate(UUID id) {
        Customer c = requireCustomer(id);
        c.setActive(false);
        c.setDeletedAt(Instant.now());
        customerRepository.save(c);
        auditService.log(c.getCompanyId(), "CUSTOMER_DEACTIVATED", "CUSTOMER", c.getId().toString(), "Deactivated customer " + c.getFullName());
    }

    private Customer requireCustomer(UUID id) {
        UUID companyId = TenantContext.requireCompanyId();
        return customerRepository.findByIdAndCompanyIdAndDeletedAtIsNull(id, companyId)
                .orElseThrow(() -> ApiException.notFound("Customer not found."));
    }

    private void apply(Customer c, CustomerRequest req) {
        c.setFullName(req.fullName().trim());
        c.setPhone(req.phone().trim());
        c.setEmail(req.email() != null && !req.email().isBlank() ? req.email().trim().toLowerCase() : null);
        c.setGstin(req.gstin() != null && !req.gstin().isBlank() ? req.gstin().trim().toUpperCase() : null);
        c.setCustomerType("BUSINESS".equalsIgnoreCase(req.customerType()) ? "BUSINESS" : "INDIVIDUAL");
        c.setAddressLine(req.addressLine().trim());
        c.setLandmark(req.landmark());
        c.setLocality(req.locality());
        c.setCity(req.city().trim());
        c.setDistrict(req.district());
        c.setState(req.state().trim());
        c.setPinCode(req.pinCode().trim());
        c.setLatitude(req.latitude());
        c.setLongitude(req.longitude());
        c.setWhatsappOptIn(req.whatsappOptIn());
        c.setNotes(req.notes());
        if (req.active() != null) c.setActive(req.active());
    }

    public record CustomerRequest(
            @NotBlank String fullName,
            @NotBlank String phone,
            @Email String email,
            String gstin,
            String customerType,
            @NotBlank String addressLine,
            String landmark,
            String locality,
            @NotBlank String city,
            String district,
            @NotBlank String state,
            @NotBlank @Pattern(regexp = "^[1-9][0-9]{5}$", message = "Enter a valid 6-digit Indian PIN code") String pinCode,
            Double latitude,
            Double longitude,
            boolean whatsappOptIn,
            String notes,
            Boolean active
    ) {}

    public record CustomerDto(
            UUID id, String fullName, String phone, String email, String gstin, String customerType,
            String addressLine, String landmark, String locality, String city, String district,
            String state, String pinCode, Double latitude, Double longitude, boolean whatsappOptIn,
            String notes, boolean active, Instant createdAt
    ) {
        public static CustomerDto from(Customer c) {
            return new CustomerDto(c.getId(), c.getFullName(), c.getPhone(), c.getEmail(), c.getGstin(),
                    c.getCustomerType(), c.getAddressLine(), c.getLandmark(), c.getLocality(), c.getCity(),
                    c.getDistrict(), c.getState(), c.getPinCode(), c.getLatitude(), c.getLongitude(),
                    c.isWhatsappOptIn(), c.getNotes(), c.isActive(), c.getCreatedAt());
        }
    }

    public record JobBrief(UUID id, String jobCode, String serviceName, LocalDate scheduledDate, String status, BigDecimal amount) {}
    public record InvoiceBrief(UUID id, String invoiceNumber, LocalDate invoiceDate, BigDecimal totalAmount, BigDecimal paidAmount, BigDecimal balanceAmount, String status) {}
    public record PaymentBrief(UUID id, String receiptNumber, BigDecimal amountInr, String paymentMethod, String status, Instant paidAt) {}
    public record ReviewBrief(UUID id, int overallRating, String comment, Instant createdAt) {}

    public record CustomerDetailDto(
            CustomerDto customer, long bookingCount,
            List<JobBrief> jobs, List<InvoiceBrief> invoices,
            List<PaymentBrief> payments, List<ReviewBrief> reviews
    ) {}

    @RestController
    @RequestMapping("/api/customers")
    @Tag(name = "Customers")
    public static class CustomerController {
        private final CustomerService service;

        public CustomerController(CustomerService service) {
            this.service = service;
        }

        @GetMapping
        @PreAuthorize("hasAnyRole('COMPANY_OWNER','ADMIN','DISPATCHER')")
        public ApiResponse<PageResponse<CustomerDto>> list(
                @RequestParam(required = false) String q,
                @RequestParam(required = false) String type,
                @RequestParam(required = false) Boolean active,
                @RequestParam(defaultValue = "0") int page,
                @RequestParam(defaultValue = "20") int size
        ) {
            return ApiResponse.ok(service.search(q, type, active, page, size));
        }

        @GetMapping("/{id}")
        @PreAuthorize("hasAnyRole('COMPANY_OWNER','ADMIN','DISPATCHER')")
        public ApiResponse<CustomerDto> get(@PathVariable UUID id) {
            return ApiResponse.ok(service.get(id));
        }

        @GetMapping("/{id}/details")
        @PreAuthorize("hasAnyRole('COMPANY_OWNER','ADMIN','DISPATCHER')")
        public ApiResponse<CustomerDetailDto> details(@PathVariable UUID id) {
            return ApiResponse.ok(service.getDetail(id));
        }

        @PostMapping
        @PreAuthorize("hasAnyRole('COMPANY_OWNER','ADMIN','DISPATCHER')")
        public ApiResponse<CustomerDto> create(@Valid @RequestBody CustomerRequest req) {
            return ApiResponse.ok("Customer created successfully.", service.create(req));
        }

        @PutMapping("/{id}")
        @PreAuthorize("hasAnyRole('COMPANY_OWNER','ADMIN','DISPATCHER')")
        public ApiResponse<CustomerDto> update(@PathVariable UUID id, @Valid @RequestBody CustomerRequest req) {
            return ApiResponse.ok("Customer updated successfully.", service.update(id, req));
        }

        @DeleteMapping("/{id}")
        @PreAuthorize("hasAnyRole('COMPANY_OWNER','ADMIN')")
        public ApiResponse<Void> delete(@PathVariable UUID id) {
            service.deactivate(id);
            return ApiResponse.message("Customer deactivated.");
        }
    }
}
