package com.taskorbit.modules.dashboard;

import com.taskorbit.common.ApiResponse;
import com.taskorbit.common.IstTime;
import com.taskorbit.common.MoneyUtil;
import com.taskorbit.domain.entity.*;
import com.taskorbit.domain.repository.*;
import com.taskorbit.security.TenantContext;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.stereotype.Service;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.time.YearMonth;
import java.time.format.TextStyle;
import java.util.*;

@Service
public class DashboardService {

    private final CustomerRepository customerRepository;
    private final TechnicianRepository technicianRepository;
    private final BookingRepository bookingRepository;
    private final JobRepository jobRepository;
    private final InvoiceRepository invoiceRepository;
    private final PaymentRepository paymentRepository;
    private final ServiceItemRepository serviceItemRepository;
    private final ServiceCategoryRepository categoryRepository;
    private final AppointmentRepository appointmentRepository;
    private final JobStatusHistoryRepository historyRepository;
    private final InventoryItemRepository inventoryItemRepository;

    public DashboardService(
            CustomerRepository customerRepository,
            TechnicianRepository technicianRepository,
            BookingRepository bookingRepository,
            JobRepository jobRepository,
            InvoiceRepository invoiceRepository,
            PaymentRepository paymentRepository,
            ServiceItemRepository serviceItemRepository,
            ServiceCategoryRepository categoryRepository,
            AppointmentRepository appointmentRepository,
            JobStatusHistoryRepository historyRepository,
            InventoryItemRepository inventoryItemRepository
    ) {
        this.customerRepository = customerRepository;
        this.technicianRepository = technicianRepository;
        this.bookingRepository = bookingRepository;
        this.jobRepository = jobRepository;
        this.invoiceRepository = invoiceRepository;
        this.paymentRepository = paymentRepository;
        this.serviceItemRepository = serviceItemRepository;
        this.categoryRepository = categoryRepository;
        this.appointmentRepository = appointmentRepository;
        this.historyRepository = historyRepository;
        this.inventoryItemRepository = inventoryItemRepository;
    }

    public DashboardOverviewDto overview() {
        UUID companyId = TenantContext.requireCompanyId();
        LocalDate today = IstTime.today();

        List<Job> jobs = jobRepository.findByCompanyIdAndDeletedAtIsNull(companyId);
        List<Booking> bookings = bookingRepository.findByCompanyIdAndDeletedAtIsNull(companyId);
        List<Invoice> invoices = invoiceRepository.findByCompanyIdOrderByCreatedAtDesc(companyId);
        List<Payment> payments = paymentRepository.findByCompanyIdOrderByCreatedAtDesc(companyId);
        List<Technician> techs = technicianRepository.findByCompanyIdAndDeletedAtIsNull(companyId);

        long totalCustomers = customerRepository.countByCompanyIdAndDeletedAtIsNull(companyId);
        long totalTechnicians = technicianRepository.countByCompanyIdAndDeletedAtIsNull(companyId);
        long totalBookings = bookings.size();
        long todaysJobs = jobs.stream().filter(j -> today.equals(j.getScheduledDate())).count();
        long pendingJobs = jobs.stream().filter(j -> List.of("OPEN", "ASSIGNED", "ACCEPTED").contains(j.getStatus())).count();
        long inProgressJobs = jobs.stream().filter(j -> List.of("TRAVELLING", "ARRIVED", "IN_PROGRESS").contains(j.getStatus())).count();
        long completedJobs = jobs.stream().filter(j -> "COMPLETED".equals(j.getStatus())).count();
        long cancelledJobs = jobs.stream().filter(j -> List.of("CANCELLED", "REJECTED").contains(j.getStatus())).count();
        long lowStockCount = inventoryItemRepository.findLowStock(companyId).size();

        BigDecimal totalRevenue = payments.stream()
                .filter(p -> "PAID".equals(p.getStatus()))
                .map(Payment::getAmountInr)
                .reduce(MoneyUtil.ZERO, BigDecimal::add);
        BigDecimal pendingPayments = invoices.stream()
                .filter(i -> !List.of("CANCELLED", "DRAFT").contains(i.getStatus()))
                .map(Invoice::getBalanceAmount)
                .reduce(MoneyUtil.ZERO, BigDecimal::add);

        // Last 6 months revenue & bookings chart from real database records
        List<MonthlyPoint> monthlySeries = new ArrayList<>();
        for (int i = 5; i >= 0; i--) {
            YearMonth ym = YearMonth.from(today).minusMonths(i);
            String label = ym.getMonth().getDisplayName(TextStyle.SHORT, Locale.ENGLISH) + " " + String.valueOf(ym.getYear()).substring(2);
            BigDecimal rev = payments.stream()
                    .filter(p -> "PAID".equals(p.getStatus()) && p.getPaidAt() != null)
                    .filter(p -> YearMonth.from(p.getPaidAt().atZone(IstTime.IST)).equals(ym))
                    .map(Payment::getAmountInr)
                    .reduce(MoneyUtil.ZERO, BigDecimal::add);
            long bCount = bookings.stream()
                    .filter(b -> YearMonth.from(b.getScheduledDate()).equals(ym)).count();
            long jDone = jobs.stream()
                    .filter(j -> "COMPLETED".equals(j.getStatus()) && YearMonth.from(j.getScheduledDate()).equals(ym)).count();
            monthlySeries.add(new MonthlyPoint(label, MoneyUtil.round(rev), bCount, jDone));
        }

        // Service category distribution
        Map<String, Long> categoryCount = new LinkedHashMap<>();
        for (Job j : jobs) {
            String catName = serviceItemRepository.findById(j.getServiceId())
                    .map(s -> s.getCategoryId() != null
                            ? categoryRepository.findById(s.getCategoryId()).map(ServiceCategory::getName).orElse("General")
                            : "General")
                    .orElse("General");
            categoryCount.merge(catName, 1L, Long::sum);
        }
        List<NameValuePoint> categorySeries = categoryCount.entrySet().stream()
                .map(e -> new NameValuePoint(e.getKey(), BigDecimal.valueOf(e.getValue()))).toList();

        // Technician performance
        List<TechPerfPoint> techPerf = techs.stream().map(t -> {
            long done = jobs.stream().filter(j -> t.getId().equals(j.getTechnicianId()) && "COMPLETED".equals(j.getStatus())).count();
            long assigned = jobs.stream().filter(j -> t.getId().equals(j.getTechnicianId())).count();
            return new TechPerfPoint(t.getFullName(), done, assigned, t.getRatingAvg());
        }).toList();

        // Payment status breakdown
        BigDecimal paidInvTotal = invoices.stream().map(Invoice::getPaidAmount).reduce(MoneyUtil.ZERO, BigDecimal::add);
        BigDecimal overdueTotal = invoices.stream()
                .filter(i -> i.getBalanceAmount().compareTo(BigDecimal.ZERO) > 0 && i.getDueDate().isBefore(today) && !"CANCELLED".equals(i.getStatus()))
                .map(Invoice::getBalanceAmount).reduce(MoneyUtil.ZERO, BigDecimal::add);
        BigDecimal dueNotOverdue = pendingPayments.subtract(overdueTotal).max(MoneyUtil.ZERO);
        List<NameValuePoint> paymentBreakdown = List.of(
                new NameValuePoint("Paid", MoneyUtil.round(paidInvTotal)),
                new NameValuePoint("Pending", MoneyUtil.round(dueNotOverdue)),
                new NameValuePoint("Overdue", MoneyUtil.round(overdueTotal))
        );

        // Recent bookings
        var recentBookings = bookingRepository.findTop10ByCompanyIdAndDeletedAtIsNullOrderByCreatedAtDesc(companyId)
                .stream().limit(6).map(b -> new RecentBookingItem(
                        b.getId(), b.getBookingRef(),
                        customerRepository.findById(b.getCustomerId()).map(Customer::getFullName).orElse("Customer"),
                        serviceItemRepository.findById(b.getServiceId()).map(ServiceItem::getName).orElse("Service"),
                        b.getScheduledDate(), b.getPreferredTimeSlot(), b.getStatus(), b.getEstimatedAmount())).toList();

        // Upcoming appointments
        var upcoming = appointmentRepository.findTop10ByCompanyIdAndStartTimeAfterOrderByStartTimeAsc(companyId, Instant.now().minusSeconds(3600))
                .stream().limit(6).map(a -> new UpcomingAppointmentItem(
                        a.getId(), a.getJobId(), a.getTitle(),
                        a.getTechnicianId() != null ? technicianRepository.findById(a.getTechnicianId()).map(Technician::getFullName).orElse("Unassigned") : "Unassigned",
                        a.getStartTime(), a.getStatus())).toList();

        // Recent activity
        var activities = historyRepository.findTop15ByCompanyIdOrderByCreatedAtDesc(companyId)
                .stream().limit(8).map(h -> new ActivityItem(
                        h.getId(), h.getToStatus(), h.getChangedByName(), h.getNote(), h.getCreatedAt())).toList();

        return new DashboardOverviewDto(
                totalCustomers, totalTechnicians, totalBookings, todaysJobs, pendingJobs,
                inProgressJobs, completedJobs, cancelledJobs, lowStockCount,
                MoneyUtil.round(totalRevenue), MoneyUtil.round(pendingPayments),
                monthlySeries, categorySeries, techPerf, paymentBreakdown,
                recentBookings, upcoming, activities
        );
    }

    public record MonthlyPoint(String month, BigDecimal revenue, long bookings, long completedJobs) {}
    public record NameValuePoint(String name, BigDecimal value) {}
    public record TechPerfPoint(String name, long completed, long assigned, BigDecimal rating) {}
    public record RecentBookingItem(UUID id, String bookingRef, String customerName, String serviceName, LocalDate scheduledDate, String slot, String status, BigDecimal amount) {}
    public record UpcomingAppointmentItem(UUID id, UUID jobId, String title, String technicianName, Instant startTime, String status) {}
    public record ActivityItem(UUID id, String status, String actor, String note, Instant createdAt) {}

    public record DashboardOverviewDto(
            long totalCustomers, long totalTechnicians, long totalBookings, long todaysJobs,
            long pendingJobs, long inProgressJobs, long completedJobs, long cancelledJobs,
            long lowStockCount, BigDecimal totalRevenueInr, BigDecimal pendingPaymentsInr,
            List<MonthlyPoint> monthlySeries, List<NameValuePoint> categorySeries,
            List<TechPerfPoint> technicianPerformance, List<NameValuePoint> paymentBreakdown,
            List<RecentBookingItem> recentBookings, List<UpcomingAppointmentItem> upcomingAppointments,
            List<ActivityItem> recentActivities
    ) {}

    @RestController
    @RequestMapping("/api/dashboard")
    @PreAuthorize("hasAnyRole('COMPANY_OWNER','ADMIN','DISPATCHER')")
    @Tag(name = "Dashboard")
    public static class DashboardController {
        private final DashboardService service;

        public DashboardController(DashboardService service) {
            this.service = service;
        }

        @GetMapping("/overview")
        public ApiResponse<DashboardOverviewDto> overview() {
            return ApiResponse.ok(service.overview());
        }
    }
}
