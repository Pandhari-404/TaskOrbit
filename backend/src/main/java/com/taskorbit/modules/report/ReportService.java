package com.taskorbit.modules.report;

import com.lowagie.text.Document;
import com.lowagie.text.Font;
import com.lowagie.text.FontFactory;
import com.lowagie.text.PageSize;
import com.lowagie.text.Paragraph;
import com.lowagie.text.Phrase;
import com.lowagie.text.pdf.PdfPCell;
import com.lowagie.text.pdf.PdfPTable;
import com.lowagie.text.pdf.PdfWriter;
import com.taskorbit.common.ApiException;
import com.taskorbit.common.ApiResponse;
import com.taskorbit.common.IstTime;
import com.taskorbit.common.MoneyUtil;
import com.taskorbit.domain.entity.*;
import com.taskorbit.domain.repository.*;
import com.taskorbit.security.TenantContext;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.stereotype.Service;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.awt.Color;
import java.io.ByteArrayOutputStream;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.nio.charset.StandardCharsets;
import java.time.LocalDate;
import java.util.*;

@Service
public class ReportService {

    private final JobRepository jobRepository;
    private final BookingRepository bookingRepository;
    private final InvoiceRepository invoiceRepository;
    private final PaymentRepository paymentRepository;
    private final ServiceItemRepository serviceRepository;
    private final TechnicianRepository technicianRepository;
    private final InventoryTransactionRepository invTxRepository;
    private final InventoryItemRepository invItemRepository;
    private final CustomerRepository customerRepository;

    public ReportService(
            JobRepository jobRepository,
            BookingRepository bookingRepository,
            InvoiceRepository invoiceRepository,
            PaymentRepository paymentRepository,
            ServiceItemRepository serviceRepository,
            TechnicianRepository technicianRepository,
            InventoryTransactionRepository invTxRepository,
            InventoryItemRepository invItemRepository,
            CustomerRepository customerRepository
    ) {
        this.jobRepository = jobRepository;
        this.bookingRepository = bookingRepository;
        this.invoiceRepository = invoiceRepository;
        this.paymentRepository = paymentRepository;
        this.serviceRepository = serviceRepository;
        this.technicianRepository = technicianRepository;
        this.invTxRepository = invTxRepository;
        this.invItemRepository = invItemRepository;
        this.customerRepository = customerRepository;
    }

    public ReportSummaryDto summary(LocalDate from, LocalDate to, UUID serviceId, UUID technicianId) {
        UUID companyId = TenantContext.requireCompanyId();
        LocalDate start = from != null ? from : IstTime.today().minusDays(30);
        LocalDate end = to != null ? to : IstTime.today();

        List<Job> jobs = jobRepository.findByCompanyIdAndScheduledDateBetweenAndDeletedAtIsNull(companyId, start, end)
                .stream()
                .filter(j -> serviceId == null || serviceId.equals(j.getServiceId()))
                .filter(j -> technicianId == null || technicianId.equals(j.getTechnicianId()))
                .toList();

        List<Payment> payments = paymentRepository.findByCompanyIdOrderByCreatedAtDesc(companyId).stream()
                .filter(p -> "PAID".equals(p.getStatus()) && p.getPaidAt() != null)
                .filter(p -> {
                    LocalDate pd = p.getPaidAt().atZone(IstTime.IST).toLocalDate();
                    return !pd.isBefore(start) && !pd.isAfter(end);
                }).toList();

        List<Invoice> invoices = invoiceRepository.findByCompanyIdOrderByCreatedAtDesc(companyId);
        BigDecimal totalCollected = payments.stream().map(Payment::getAmountInr).reduce(MoneyUtil.ZERO, BigDecimal::add);
        BigDecimal pendingInvoicesAmount = invoices.stream()
                .filter(i -> !"CANCELLED".equals(i.getStatus()) && !"DRAFT".equals(i.getStatus()))
                .map(Invoice::getBalanceAmount).reduce(MoneyUtil.ZERO, BigDecimal::add);
        long totalJobs = jobs.size();
        long completed = jobs.stream().filter(j -> "COMPLETED".equals(j.getStatus())).count();
        long cancelled = jobs.stream().filter(j -> List.of("CANCELLED", "REJECTED").contains(j.getStatus())).count();
        double completionRate = totalJobs == 0 ? 0.0 : round1((completed * 100.0) / totalJobs);
        double cancellationRate = totalJobs == 0 ? 0.0 : round1((cancelled * 100.0) / totalJobs);

        Map<String, BigDecimal> svcRevMap = new LinkedHashMap<>();
        Map<String, Long> svcCountMap = new LinkedHashMap<>();
        for (Job j : jobs) {
            String name = serviceRepository.findById(j.getServiceId()).map(ServiceItem::getName).orElse("Service");
            BigDecimal amt = j.getFinalCost() != null ? j.getFinalCost() : j.getEstimatedCost();
            svcRevMap.merge(name, amt, BigDecimal::add);
            svcCountMap.merge(name, 1L, Long::sum);
        }
        List<ServiceRevenueRow> serviceRevenue = svcRevMap.entrySet().stream()
                .map(e -> new ServiceRevenueRow(e.getKey(), svcCountMap.getOrDefault(e.getKey(), 0L), MoneyUtil.round(e.getValue())))
                .sorted(Comparator.comparing(ServiceRevenueRow::revenue).reversed()).toList();

        Map<UUID, List<Job>> byTech = new LinkedHashMap<>();
        for (Job j : jobs) {
            if (j.getTechnicianId() != null) {
                byTech.computeIfAbsent(j.getTechnicianId(), k -> new ArrayList<>()).add(j);
            }
        }
        List<TechReportRow> techRows = byTech.entrySet().stream().map(e -> {
            Technician t = technicianRepository.findById(e.getKey()).orElse(null);
            long done = e.getValue().stream().filter(j -> "COMPLETED".equals(j.getStatus())).count();
            BigDecimal rev = e.getValue().stream().filter(j -> "COMPLETED".equals(j.getStatus()))
                    .map(j -> j.getFinalCost() != null ? j.getFinalCost() : j.getEstimatedCost())
                    .reduce(MoneyUtil.ZERO, BigDecimal::add);
            return new TechReportRow(t != null ? t.getFullName() : "Technician", e.getValue().size(), done, MoneyUtil.round(rev), t != null ? t.getRatingAvg() : BigDecimal.ZERO);
        }).toList();

        long invUsageCount = invTxRepository.findTop50ByCompanyIdOrderByCreatedAtDesc(companyId).stream()
                .filter(tx -> "JOB_USAGE".equals(tx.getTransactionType())).count();
        long newCustomers = customerRepository.findByCompanyIdAndDeletedAtIsNull(companyId).stream()
                .filter(c -> {
                    LocalDate cd = c.getCreatedAt().atZone(IstTime.IST).toLocalDate();
                    return !cd.isBefore(start) && !cd.isAfter(end);
                }).count();
        long bookingsInRange = bookingRepository.findByCompanyIdAndDeletedAtIsNull(companyId).stream()
                .filter(b -> !b.getScheduledDate().isBefore(start) && !b.getScheduledDate().isAfter(end)).count();

        return new ReportSummaryDto(start, end, MoneyUtil.round(totalCollected), MoneyUtil.round(pendingInvoicesAmount),
                bookingsInRange, totalJobs, completed, cancelled, completionRate, cancellationRate,
                newCustomers, invUsageCount, serviceRevenue, techRows);
    }

    public byte[] exportCsv(LocalDate from, LocalDate to, UUID serviceId, UUID technicianId) {
        ReportSummaryDto s = summary(from, to, serviceId, technicianId);
        StringBuilder sb = new StringBuilder();
        sb.append("TaskOrbit Business Report,").append(s.from()).append(" to ").append(s.to()).append("\n");
        sb.append("Total Revenue Collected (INR),").append(s.totalRevenueCollected()).append("\n");
        sb.append("Pending Invoices (INR),").append(s.pendingInvoicesAmount()).append("\n");
        sb.append("Bookings,").append(s.totalBookings()).append("\n");
        sb.append("Jobs Total,").append(s.totalJobs()).append("\n");
        sb.append("Completion Rate (%),").append(s.completionRate()).append("\n");
        sb.append("Cancellation Rate (%),").append(s.cancellationRate()).append("\n");
        sb.append("New Customers,").append(s.newCustomers()).append("\n\n");
        sb.append("Service,Jobs,Revenue (INR)\n");
        for (var r : s.serviceRevenue()) {
            sb.append(csvSafe(r.serviceName())).append(",").append(r.jobCount()).append(",").append(r.revenue()).append("\n");
        }
        sb.append("\nTechnician,Assigned Jobs,Completed Jobs,Revenue (INR),Rating\n");
        for (var t : s.technicianPerformance()) {
            sb.append(csvSafe(t.technicianName())).append(",").append(t.assignedJobs()).append(",")
                    .append(t.completedJobs()).append(",").append(t.revenue()).append(",").append(t.rating()).append("\n");
        }
        return sb.toString().getBytes(StandardCharsets.UTF_8);
    }

    public byte[] exportPdf(LocalDate from, LocalDate to, UUID serviceId, UUID technicianId) {
        ReportSummaryDto s = summary(from, to, serviceId, technicianId);
        try (ByteArrayOutputStream out = new ByteArrayOutputStream()) {
            Document doc = new Document(PageSize.A4, 36, 36, 36, 36);
            PdfWriter.getInstance(doc, out);
            doc.open();
            Font title = FontFactory.getFont(FontFactory.HELVETICA_BOLD, 16, new Color(15, 23, 42));
            Font head = FontFactory.getFont(FontFactory.HELVETICA_BOLD, 10, new Color(30, 41, 59));
            Font body = FontFactory.getFont(FontFactory.HELVETICA, 9, new Color(51, 65, 85));
            doc.add(new Paragraph("TaskOrbit Analytics Report", title));
            doc.add(new Paragraph("Period: " + s.from() + " to " + s.to() + " (IST)", body));
            doc.add(new Paragraph(" "));
            doc.add(new Paragraph("Revenue Collected: INR " + s.totalRevenueCollected()
                    + " | Pending Invoices: INR " + s.pendingInvoicesAmount()
                    + " | Completion Rate: " + s.completionRate() + "%"
                    + " | Cancellation Rate: " + s.cancellationRate() + "%", body));
            doc.add(new Paragraph(" "));
            doc.add(new Paragraph("Service-wise Revenue", head));
            PdfPTable svcTable = new PdfPTable(new float[]{4f, 1.5f, 2f});
            svcTable.setWidthPercentage(100);
            headerCell(svcTable, "Service", head);
            headerCell(svcTable, "Jobs", head);
            headerCell(svcTable, "Revenue (INR)", head);
            for (var r : s.serviceRevenue()) {
                svcTable.addCell(new Phrase(r.serviceName(), body));
                svcTable.addCell(new Phrase(String.valueOf(r.jobCount()), body));
                svcTable.addCell(new Phrase(r.revenue().toPlainString(), body));
            }
            doc.add(svcTable);
            doc.add(new Paragraph(" "));
            doc.add(new Paragraph("Technician Performance", head));
            PdfPTable techTable = new PdfPTable(new float[]{3f, 1.5f, 1.5f, 2f, 1.2f});
            techTable.setWidthPercentage(100);
            headerCell(techTable, "Technician", head);
            headerCell(techTable, "Assigned", head);
            headerCell(techTable, "Completed", head);
            headerCell(techTable, "Revenue (INR)", head);
            headerCell(techTable, "Rating", head);
            for (var t : s.technicianPerformance()) {
                techTable.addCell(new Phrase(t.technicianName(), body));
                techTable.addCell(new Phrase(String.valueOf(t.assignedJobs()), body));
                techTable.addCell(new Phrase(String.valueOf(t.completedJobs()), body));
                techTable.addCell(new Phrase(t.revenue().toPlainString(), body));
                techTable.addCell(new Phrase(t.rating().toPlainString(), body));
            }
            doc.add(techTable);
            doc.close();
            return out.toByteArray();
        } catch (Exception e) {
            throw ApiException.badRequest("Could not export PDF report: " + e.getMessage());
        }
    }

    private void headerCell(PdfPTable table, String text, Font font) {
        PdfPCell c = new PdfPCell(new Phrase(text, font));
        c.setBackgroundColor(new Color(241, 245, 249));
        c.setPadding(5);
        table.addCell(c);
    }

    private double round1(double v) {
        return BigDecimal.valueOf(v).setScale(1, RoundingMode.HALF_UP).doubleValue();
    }

    private String csvSafe(String v) {
        return "\"" + (v == null ? "" : v.replace("\"", "\"\"")) + "\"";
    }

    public record ServiceRevenueRow(String serviceName, long jobCount, BigDecimal revenue) {}
    public record TechReportRow(String technicianName, long assignedJobs, long completedJobs, BigDecimal revenue, BigDecimal rating) {}

    public record ReportSummaryDto(
            LocalDate from, LocalDate to, BigDecimal totalRevenueCollected, BigDecimal pendingInvoicesAmount,
            long totalBookings, long totalJobs, long completedJobs, long cancelledJobs,
            double completionRate, double cancellationRate, long newCustomers, long inventoryUsageMovements,
            List<ServiceRevenueRow> serviceRevenue, List<TechReportRow> technicianPerformance
    ) {}

    @RestController
    @RequestMapping("/api/reports")
    @PreAuthorize("hasAnyRole('COMPANY_OWNER','ADMIN')")
    @Tag(name = "Reports & Analytics")
    public static class ReportController {
        private final ReportService service;

        public ReportController(ReportService service) {
            this.service = service;
        }

        @GetMapping("/summary")
        public ApiResponse<ReportSummaryDto> summary(
                @RequestParam(required = false) LocalDate from,
                @RequestParam(required = false) LocalDate to,
                @RequestParam(required = false) UUID serviceId,
                @RequestParam(required = false) UUID technicianId
        ) {
            return ApiResponse.ok(service.summary(from, to, serviceId, technicianId));
        }

        @GetMapping("/export/csv")
        public ResponseEntity<byte[]> exportCsv(
                @RequestParam(required = false) LocalDate from,
                @RequestParam(required = false) LocalDate to,
                @RequestParam(required = false) UUID serviceId,
                @RequestParam(required = false) UUID technicianId
        ) {
            return ResponseEntity.ok()
                    .contentType(MediaType.parseMediaType("text/csv"))
                    .header(HttpHeaders.CONTENT_DISPOSITION, "attachment; filename=\"taskorbit-report.csv\"")
                    .body(service.exportCsv(from, to, serviceId, technicianId));
        }

        @GetMapping("/export/pdf")
        public ResponseEntity<byte[]> exportPdf(
                @RequestParam(required = false) LocalDate from,
                @RequestParam(required = false) LocalDate to,
                @RequestParam(required = false) UUID serviceId,
                @RequestParam(required = false) UUID technicianId
        ) {
            return ResponseEntity.ok()
                    .contentType(MediaType.APPLICATION_PDF)
                    .header(HttpHeaders.CONTENT_DISPOSITION, "attachment; filename=\"taskorbit-report.pdf\"")
                    .body(service.exportPdf(from, to, serviceId, technicianId));
        }
    }
}
