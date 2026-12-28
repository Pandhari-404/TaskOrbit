package com.taskorbit.modules.invoice;

import com.lowagie.text.Document;
import com.lowagie.text.Element;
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
import com.taskorbit.common.PageResponse;
import com.taskorbit.domain.entity.*;
import com.taskorbit.domain.repository.*;
import com.taskorbit.modules.audit.AuditService;
import com.taskorbit.modules.notification.NotificationService;
import com.taskorbit.security.AuthPrincipal;
import com.taskorbit.security.TenantContext;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.*;

import java.awt.Color;
import java.io.ByteArrayOutputStream;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.Instant;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

@Service
public class InvoiceService {

    private static final BigDecimal TWO = new BigDecimal("2");
    private static final BigDecimal HUNDRED = new BigDecimal("100");

    private final InvoiceRepository invoiceRepository;
    private final InvoiceItemRepository invoiceItemRepository;
    private final InvoiceSequenceRepository sequenceRepository;
    private final CompanyRepository companyRepository;
    private final CompanySettingsRepository settingsRepository;
    private final CustomerRepository customerRepository;
    private final JobRepository jobRepository;
    private final JobMaterialRepository jobMaterialRepository;
    private final ServiceItemRepository serviceItemRepository;
    private final InventoryItemRepository inventoryItemRepository;
    private final NotificationService notificationService;
    private final AuditService auditService;

    public InvoiceService(
            InvoiceRepository invoiceRepository,
            InvoiceItemRepository invoiceItemRepository,
            InvoiceSequenceRepository sequenceRepository,
            CompanyRepository companyRepository,
            CompanySettingsRepository settingsRepository,
            CustomerRepository customerRepository,
            JobRepository jobRepository,
            JobMaterialRepository jobMaterialRepository,
            ServiceItemRepository serviceItemRepository,
            InventoryItemRepository inventoryItemRepository,
            NotificationService notificationService,
            AuditService auditService
    ) {
        this.invoiceRepository = invoiceRepository;
        this.invoiceItemRepository = invoiceItemRepository;
        this.sequenceRepository = sequenceRepository;
        this.companyRepository = companyRepository;
        this.settingsRepository = settingsRepository;
        this.customerRepository = customerRepository;
        this.jobRepository = jobRepository;
        this.jobMaterialRepository = jobMaterialRepository;
        this.serviceItemRepository = serviceItemRepository;
        this.inventoryItemRepository = inventoryItemRepository;
        this.notificationService = notificationService;
        this.auditService = auditService;
    }

    /**
     * Pure GST calculation helper (unit-testable).
     * Supports CGST+SGST (intra-state), IGST (inter-state), TAX_EXCLUSIVE, TAX_INCLUSIVE, and EXEMPT.
     */
    public static CalculatedLine calculateLine(
            BigDecimal quantity, BigDecimal unitPrice, BigDecimal discountAmount,
            String taxMode, BigDecimal gstRate, boolean interState
    ) {
        BigDecimal qty = quantity != null ? quantity : BigDecimal.ONE;
        BigDecimal price = unitPrice != null ? unitPrice : BigDecimal.ZERO;
        BigDecimal gross = MoneyUtil.round(qty.multiply(price));
        BigDecimal discount = MoneyUtil.round(discountAmount != null ? discountAmount : BigDecimal.ZERO);
        if (discount.compareTo(gross) > 0) discount = gross;
        BigDecimal netAfterDiscount = MoneyUtil.round(gross.subtract(discount));

        String mode = taxMode != null ? taxMode.toUpperCase() : "TAX_EXCLUSIVE";
        BigDecimal rate = (gstRate != null && !"EXEMPT".equals(mode)) ? gstRate : BigDecimal.ZERO;

        BigDecimal taxable;
        BigDecimal totalTax;
        if ("EXEMPT".equals(mode) || rate.compareTo(BigDecimal.ZERO) <= 0) {
            taxable = netAfterDiscount;
            totalTax = MoneyUtil.ZERO;
            rate = MoneyUtil.ZERO;
        } else if ("TAX_INCLUSIVE".equals(mode)) {
            BigDecimal divisor = BigDecimal.ONE.add(rate.divide(HUNDRED, 6, RoundingMode.HALF_UP));
            taxable = netAfterDiscount.divide(divisor, 2, RoundingMode.HALF_UP);
            totalTax = MoneyUtil.round(netAfterDiscount.subtract(taxable));
        } else {
            taxable = netAfterDiscount;
            totalTax = MoneyUtil.percent(taxable, rate);
        }

        BigDecimal cgstRate = BigDecimal.ZERO, cgst = MoneyUtil.ZERO;
        BigDecimal sgstRate = BigDecimal.ZERO, sgst = MoneyUtil.ZERO;
        BigDecimal igstRate = BigDecimal.ZERO, igst = MoneyUtil.ZERO;
        if (totalTax.compareTo(BigDecimal.ZERO) > 0) {
            if (interState) {
                igstRate = rate;
                igst = totalTax;
            } else {
                cgstRate = rate.divide(TWO, 2, RoundingMode.HALF_UP);
                sgstRate = rate.subtract(cgstRate);
                cgst = totalTax.divide(TWO, 2, RoundingMode.HALF_UP);
                sgst = totalTax.subtract(cgst);
            }
        }
        BigDecimal lineTotal = MoneyUtil.round(taxable.add(totalTax));
        return new CalculatedLine(gross, discount, taxable, rate, cgstRate, cgst, sgstRate, sgst, igstRate, igst, totalTax, lineTotal);
    }

    public PageResponse<InvoiceDto> search(String status, UUID customerId, String q, int page, int size) {
        UUID companyId = TenantContext.requireCompanyId();
        AuthPrincipal user = TenantContext.currentUser();
        UUID effCust = customerId;
        if (user.hasRole("CUSTOMER") && !user.isStaff()) {
            effCust = customerRepository.findByUserIdAndCompanyIdAndDeletedAtIsNull(user.userId(), companyId)
                    .map(Customer::getId).orElse(null);
            if (effCust == null) return PageResponse.of(List.of(), page, size, 0);
        }
        var res = invoiceRepository.search(
                companyId,
                status != null && !status.isBlank() ? status.toUpperCase() : null,
                effCust,
                q != null && !q.isBlank() ? q.trim() : null,
                PageRequest.of(page, size, Sort.by(Sort.Direction.DESC, "createdAt"))
        );
        return PageResponse.from(res, this::toDtoSummary);
    }

    public InvoiceDto get(UUID id) {
        Invoice inv = requireInvoice(id);
        enforceReadAccess(inv);
        return toDtoWithItems(inv);
    }

    @Transactional
    public InvoiceDto create(CreateInvoiceRequest req) {
        UUID companyId = TenantContext.requireCompanyId();
        Company company = companyRepository.findById(companyId)
                .orElseThrow(() -> ApiException.notFound("Company not found."));
        CompanySettings settings = settingsRepository.findByCompanyId(companyId).orElse(new CompanySettings());
        Customer customer = customerRepository.findByIdAndCompanyIdAndDeletedAtIsNull(req.customerId(), companyId)
                .orElseThrow(() -> ApiException.notFound("Customer not found."));

        LocalDate invoiceDate = req.invoiceDate() != null ? req.invoiceDate() : IstTime.today();
        LocalDate dueDate = req.dueDate() != null ? req.dueDate() : invoiceDate.plusDays(7);
        String fy = IstTime.financialYearFor(invoiceDate);
        String prefix = settings.getInvoicePrefix() != null ? settings.getInvoicePrefix() : "INV";
        String invoiceNumber = nextInvoiceNumber(companyId, prefix, fy);

        String pos = req.placeOfSupplyState() != null && !req.placeOfSupplyState().isBlank()
                ? req.placeOfSupplyState().trim() : customer.getState();
        boolean interState = company.getState() != null && pos != null
                && !company.getState().equalsIgnoreCase(pos);

        Invoice inv = new Invoice();
        inv.setCompanyId(companyId);
        inv.setInvoiceNumber(invoiceNumber);
        inv.setFinancialYear(fy);
        inv.setDocumentType(req.documentType() != null ? req.documentType().toUpperCase() : "TAX_INVOICE");
        inv.setJobId(req.jobId());
        inv.setCustomerId(customer.getId());
        inv.setCompanyNameSnapshot(company.getName());
        inv.setCompanyAddressSnapshot(company.getAddressLine() + ", " + company.getCity() + ", " + company.getState() + " - " + company.getPinCode());
        inv.setCompanyGstinSnapshot(company.getGstin());
        inv.setCustomerNameSnapshot(customer.getFullName());
        inv.setCustomerAddressSnapshot(customer.getAddressLine() + ", " + customer.getCity() + ", " + customer.getState() + " - " + customer.getPinCode());
        inv.setCustomerGstinSnapshot(customer.getGstin());
        inv.setPlaceOfSupplyState(pos);
        inv.setInterState(interState);
        inv.setInvoiceDate(invoiceDate);
        inv.setDueDate(dueDate);
        inv.setStatus(req.draft() ? "DRAFT" : "ISSUED");
        inv.setEinvoiceStatus("NOT_APPLICABLE");
        inv.setNotes(req.notes());
        inv.setTerms(req.terms() != null ? req.terms() : settings.getInvoiceTerms());

        BigDecimal subtotal = MoneyUtil.ZERO, totalDiscount = MoneyUtil.ZERO, taxable = MoneyUtil.ZERO;
        BigDecimal cgst = MoneyUtil.ZERO, sgst = MoneyUtil.ZERO, igst = MoneyUtil.ZERO, total = MoneyUtil.ZERO;
        inv = invoiceRepository.save(inv);

        List<InvoiceItem> savedItems = new ArrayList<>();
        for (InvoiceItemRequest lineReq : req.items()) {
            CalculatedLine calc = calculateLine(
                    lineReq.quantity(), lineReq.unitPrice(), lineReq.discountAmount(),
                    lineReq.taxMode(), lineReq.gstRate(), interState
            );
            InvoiceItem item = new InvoiceItem();
            item.setCompanyId(companyId);
            item.setInvoiceId(inv.getId());
            item.setDescription(lineReq.description());
            item.setSacHsnCode(lineReq.sacHsnCode());
            item.setQuantity(MoneyUtil.round(lineReq.quantity()));
            item.setUnitPrice(MoneyUtil.round(lineReq.unitPrice()));
            item.setDiscountAmount(calc.discount());
            item.setTaxMode(lineReq.taxMode() != null ? lineReq.taxMode().toUpperCase() : "TAX_EXCLUSIVE");
            item.setGstRate(calc.gstRate());
            item.setTaxableAmount(calc.taxable());
            item.setCgstRate(calc.cgstRate());
            item.setCgstAmount(calc.cgst());
            item.setSgstRate(calc.sgstRate());
            item.setSgstAmount(calc.sgst());
            item.setIgstRate(calc.igstRate());
            item.setIgstAmount(calc.igst());
            item.setLineTotal(calc.lineTotal());
            savedItems.add(invoiceItemRepository.save(item));

            subtotal = subtotal.add(calc.gross());
            totalDiscount = totalDiscount.add(calc.discount());
            taxable = taxable.add(calc.taxable());
            cgst = cgst.add(calc.cgst());
            sgst = sgst.add(calc.sgst());
            igst = igst.add(calc.igst());
            total = total.add(calc.lineTotal());
        }

        inv.setSubtotalAmount(MoneyUtil.round(subtotal));
        inv.setDiscountAmount(MoneyUtil.round(totalDiscount));
        inv.setTaxableAmount(MoneyUtil.round(taxable));
        inv.setCgstAmount(MoneyUtil.round(cgst));
        inv.setSgstAmount(MoneyUtil.round(sgst));
        inv.setIgstAmount(MoneyUtil.round(igst));
        inv.setTotalTaxAmount(MoneyUtil.round(cgst.add(sgst).add(igst)));
        inv.setTotalAmount(MoneyUtil.round(total));
        inv.setPaidAmount(MoneyUtil.ZERO);
        inv.setBalanceAmount(MoneyUtil.round(total));
        inv = invoiceRepository.save(inv);

        auditService.log(companyId, "INVOICE_CREATED", "INVOICE", inv.getId().toString(),
                "Generated " + inv.getInvoiceNumber() + " for INR " + inv.getTotalAmount());
        return toDto(inv, savedItems);
    }

    @Transactional
    public InvoiceDto generateFromJob(UUID jobId) {
        UUID companyId = TenantContext.requireCompanyId();
        Job job = jobRepository.findByIdAndCompanyIdAndDeletedAtIsNull(jobId, companyId)
                .orElseThrow(() -> ApiException.notFound("Job not found."));
        ServiceItem service = serviceItemRepository.findById(job.getServiceId())
                .orElseThrow(() -> ApiException.notFound("Service not found."));
        List<InvoiceItemRequest> lines = new ArrayList<>();
        lines.add(new InvoiceItemRequest(
                service.getName() + " (Job " + job.getJobCode() + ")",
                service.getSacHsnCode(),
                BigDecimal.ONE,
                job.getEstimatedCost(),
                BigDecimal.ZERO,
                service.isGstApplicable() ? service.getTaxMode() : "EXEMPT",
                service.isGstApplicable() ? service.getGstRate() : BigDecimal.ZERO
        ));
        for (JobMaterial m : jobMaterialRepository.findByCompanyIdAndJobIdOrderByCreatedAtAsc(companyId, jobId)) {
            InventoryItem invItem = inventoryItemRepository.findById(m.getItemId()).orElse(null);
            lines.add(new InvoiceItemRequest(
                    invItem != null ? invItem.getName() : "Service Material",
                    invItem != null ? invItem.getSku() : null,
                    m.getQuantity(),
                    m.getUnitPrice(),
                    BigDecimal.ZERO,
                    "TAX_EXCLUSIVE",
                    invItem != null ? invItem.getGstRate() : new BigDecimal("18.00")
            ));
        }
        return create(new CreateInvoiceRequest(
                job.getCustomerId(), job.getId(), "TAX_INVOICE", null,
                IstTime.today(), IstTime.today().plusDays(7), false,
                "Invoice generated from job " + job.getJobCode(), null, lines
        ));
    }

    @Transactional
    public InvoiceDto issueInvoice(UUID id) {
        Invoice inv = requireInvoice(id);
        if (!"DRAFT".equals(inv.getStatus())) {
            throw ApiException.badRequest("Only draft invoices can be issued.");
        }
        inv.setStatus("ISSUED");
        return toDtoWithItems(invoiceRepository.save(inv));
    }

    @Transactional
    public InvoiceDto sendToCustomer(UUID id) {
        Invoice inv = requireInvoice(id);
        Customer c = customerRepository.findById(inv.getCustomerId()).orElse(null);
        if (c != null && c.getEmail() != null) {
            notificationService.sendEmail(c.getEmail(),
                    "Invoice " + inv.getInvoiceNumber() + " from " + inv.getCompanyNameSnapshot(),
                    "Your invoice " + inv.getInvoiceNumber() + " for INR " + inv.getTotalAmount() + " is ready. Balance due: INR " + inv.getBalanceAmount());
        }
        if (c != null && c.getUserId() != null) {
            notificationService.notifyUser(inv.getCompanyId(), c.getUserId(), "INVOICE_GENERATED",
                    "New Invoice " + inv.getInvoiceNumber(),
                    "Amount: INR " + inv.getTotalAmount() + ". Due: " + inv.getDueDate(), "INVOICE", inv.getId());
        }
        return toDtoWithItems(inv);
    }

    public byte[] generatePdf(UUID id) {
        Invoice inv = requireInvoice(id);
        enforceReadAccess(inv);
        List<InvoiceItem> items = invoiceItemRepository.findByCompanyIdAndInvoiceId(inv.getCompanyId(), inv.getId());

        try (ByteArrayOutputStream out = new ByteArrayOutputStream()) {
            Document doc = new Document(PageSize.A4, 36, 36, 36, 36);
            PdfWriter.getInstance(doc, out);
            doc.open();

            Font titleFont = FontFactory.getFont(FontFactory.HELVETICA_BOLD, 18, new Color(15, 23, 42));
            Font headFont = FontFactory.getFont(FontFactory.HELVETICA_BOLD, 10, new Color(30, 41, 59));
            Font bodyFont = FontFactory.getFont(FontFactory.HELVETICA, 9, new Color(51, 65, 85));
            Font smallMuted = FontFactory.getFont(FontFactory.HELVETICA, 8, new Color(100, 116, 139));

            Paragraph header = new Paragraph(inv.getCompanyNameSnapshot(), titleFont);
            doc.add(header);
            if (inv.getCompanyAddressSnapshot() != null) {
                doc.add(new Paragraph(inv.getCompanyAddressSnapshot(), bodyFont));
            }
            if (inv.getCompanyGstinSnapshot() != null) {
                doc.add(new Paragraph("GSTIN: " + inv.getCompanyGstinSnapshot(), bodyFont));
            }
            doc.add(new Paragraph(" "));

            String docLabel = "CREDIT_NOTE".equals(inv.getDocumentType()) ? "CREDIT NOTE"
                    : (inv.getCompanyGstinSnapshot() != null ? "TAX INVOICE" : "BILL OF SUPPLY / INVOICE");
            Paragraph invTitle = new Paragraph(docLabel + " — " + inv.getInvoiceNumber(), headFont);
            doc.add(invTitle);
            doc.add(new Paragraph("Invoice Date: " + inv.getInvoiceDate() + "   |   Due Date: " + inv.getDueDate()
                    + "   |   FY: " + inv.getFinancialYear() + "   |   Status: " + inv.getStatus(), bodyFont));
            doc.add(new Paragraph("Place of Supply: " + (inv.getPlaceOfSupplyState() != null ? inv.getPlaceOfSupplyState() : "-")
                    + " (" + (inv.isInterState() ? "Inter-State IGST" : "Intra-State CGST/SGST") + ")", smallMuted));
            doc.add(new Paragraph(" "));

            Paragraph billTo = new Paragraph("Bill To: " + inv.getCustomerNameSnapshot(), headFont);
            doc.add(billTo);
            if (inv.getCustomerAddressSnapshot() != null) {
                doc.add(new Paragraph(inv.getCustomerAddressSnapshot(), bodyFont));
            }
            if (inv.getCustomerGstinSnapshot() != null) {
                doc.add(new Paragraph("Customer GSTIN: " + inv.getCustomerGstinSnapshot(), bodyFont));
            }
            doc.add(new Paragraph(" "));

            PdfPTable table = new PdfPTable(new float[]{4f, 1.2f, 1f, 1.4f, 1.4f, 1.2f, 1.5f});
            table.setWidthPercentage(100);
            addCell(table, "Description", headFont, true);
            addCell(table, "SAC/HSN", headFont, true);
            addCell(table, "Qty", headFont, true);
            addCell(table, "Rate", headFont, true);
            addCell(table, "Taxable", headFont, true);
            addCell(table, "GST %", headFont, true);
            addCell(table, "Total", headFont, true);

            for (InvoiceItem it : items) {
                addCell(table, it.getDescription(), bodyFont, false);
                addCell(table, it.getSacHsnCode() != null ? it.getSacHsnCode() : "-", bodyFont, false);
                addCell(table, it.getQuantity().toPlainString(), bodyFont, false);
                addCell(table, it.getUnitPrice().toPlainString(), bodyFont, false);
                addCell(table, it.getTaxableAmount().toPlainString(), bodyFont, false);
                addCell(table, it.getGstRate().toPlainString() + "%", bodyFont, false);
                addCell(table, it.getLineTotal().toPlainString(), bodyFont, false);
            }
            doc.add(table);
            doc.add(new Paragraph(" "));

            Paragraph totals = new Paragraph();
            totals.setAlignment(Element.ALIGN_RIGHT);
            totals.setFont(bodyFont);
            totals.add("Subtotal: INR " + inv.getSubtotalAmount() + "\n");
            totals.add("Discount: INR " + inv.getDiscountAmount() + "\n");
            totals.add("Taxable Amount: INR " + inv.getTaxableAmount() + "\n");
            if (inv.isInterState()) {
                totals.add("IGST: INR " + inv.getIgstAmount() + "\n");
            } else {
                totals.add("CGST: INR " + inv.getCgstAmount() + "\n");
                totals.add("SGST: INR " + inv.getSgstAmount() + "\n");
            }
            totals.add(new Phrase("Grand Total: INR " + inv.getTotalAmount() + "\n", headFont));
            totals.add("Paid: INR " + inv.getPaidAmount() + "   |   Balance Due: INR " + inv.getBalanceAmount());
            doc.add(totals);

            doc.add(new Paragraph(" "));
            if (inv.getTerms() != null && !inv.getTerms().isBlank()) {
                doc.add(new Paragraph("Terms: " + inv.getTerms(), smallMuted));
            }
            doc.add(new Paragraph("Generated by TaskOrbit. Note: Standard PDF invoice; not a government-registered IRN e-invoice unless integrated via an authorized IRP/GSP.", smallMuted));
            doc.close();
            return out.toByteArray();
        } catch (Exception e) {
            throw ApiException.badRequest("Could not generate invoice PDF: " + e.getMessage());
        }
    }

    private void addCell(PdfPTable table, String text, Font font, boolean header) {
        PdfPCell cell = new PdfPCell(new Phrase(text, font));
        cell.setPadding(6);
        if (header) {
            cell.setBackgroundColor(new Color(241, 245, 249));
        }
        table.addCell(cell);
    }

    private String nextInvoiceNumber(UUID companyId, String prefix, String fy) {
        InvoiceSequence seq = sequenceRepository.findForUpdate(companyId, fy).orElseGet(() -> {
            InvoiceSequence s = new InvoiceSequence();
            s.setCompanyId(companyId);
            s.setFinancialYear(fy);
            s.setLastNumber(0);
            return sequenceRepository.save(s);
        });
        int next = seq.getLastNumber() + 1;
        seq.setLastNumber(next);
        sequenceRepository.save(seq);
        return String.format("%s/%s/%04d", prefix, fy, next);
    }

    private Invoice requireInvoice(UUID id) {
        return invoiceRepository.findByIdAndCompanyId(id, TenantContext.requireCompanyId())
                .orElseThrow(() -> ApiException.notFound("Invoice not found."));
    }

    private void enforceReadAccess(Invoice inv) {
        AuthPrincipal user = TenantContext.currentUser();
        if (user.isStaff()) return;
        if (user.hasRole("CUSTOMER")) {
            UUID myCustId = customerRepository.findByUserIdAndCompanyIdAndDeletedAtIsNull(user.userId(), inv.getCompanyId())
                    .map(Customer::getId).orElse(null);
            if (inv.getCustomerId().equals(myCustId)) return;
        }
        throw ApiException.forbidden("You do not have access to this invoice.");
    }

    public InvoiceDto toDtoSummary(Invoice inv) {
        return toDto(inv, List.of());
    }

    public InvoiceDto toDtoWithItems(Invoice inv) {
        return toDto(inv, invoiceItemRepository.findByCompanyIdAndInvoiceId(inv.getCompanyId(), inv.getId()));
    }

    private InvoiceDto toDto(Invoice i, List<InvoiceItem> items) {
        var itemDtos = items.stream().map(it -> new InvoiceItemDto(
                it.getId(), it.getDescription(), it.getSacHsnCode(), it.getQuantity(), it.getUnitPrice(),
                it.getDiscountAmount(), it.getTaxMode(), it.getGstRate(), it.getTaxableAmount(),
                it.getCgstRate(), it.getCgstAmount(), it.getSgstRate(), it.getSgstAmount(),
                it.getIgstRate(), it.getIgstAmount(), it.getLineTotal())).toList();
        return new InvoiceDto(i.getId(), i.getInvoiceNumber(), i.getFinancialYear(), i.getDocumentType(),
                i.getJobId(), i.getCustomerId(), i.getCompanyNameSnapshot(), i.getCompanyAddressSnapshot(),
                i.getCompanyGstinSnapshot(), i.getCustomerNameSnapshot(), i.getCustomerAddressSnapshot(),
                i.getCustomerGstinSnapshot(), i.getPlaceOfSupplyState(), i.isInterState(),
                i.getInvoiceDate(), i.getDueDate(), i.getSubtotalAmount(), i.getDiscountAmount(),
                i.getTaxableAmount(), i.getCgstAmount(), i.getSgstAmount(), i.getIgstAmount(),
                i.getTotalTaxAmount(), i.getTotalAmount(), i.getPaidAmount(), i.getBalanceAmount(),
                i.getStatus(), i.getEinvoiceStatus(), i.getEinvoiceIrn(), i.getNotes(), i.getTerms(),
                itemDtos, i.getCreatedAt());
    }

    public record CalculatedLine(
            BigDecimal gross, BigDecimal discount, BigDecimal taxable, BigDecimal gstRate,
            BigDecimal cgstRate, BigDecimal cgst, BigDecimal sgstRate, BigDecimal sgst,
            BigDecimal igstRate, BigDecimal igst, BigDecimal totalTax, BigDecimal lineTotal
    ) {}

    public record InvoiceItemRequest(
            String description, String sacHsnCode, @NotNull BigDecimal quantity,
            @NotNull BigDecimal unitPrice, BigDecimal discountAmount, String taxMode, BigDecimal gstRate
    ) {}

    public record CreateInvoiceRequest(
            @NotNull UUID customerId, UUID jobId, String documentType, String placeOfSupplyState,
            LocalDate invoiceDate, LocalDate dueDate, boolean draft, String notes, String terms,
            @NotEmpty List<InvoiceItemRequest> items
    ) {}

    public record InvoiceItemDto(
            UUID id, String description, String sacHsnCode, BigDecimal quantity, BigDecimal unitPrice,
            BigDecimal discountAmount, String taxMode, BigDecimal gstRate, BigDecimal taxableAmount,
            BigDecimal cgstRate, BigDecimal cgstAmount, BigDecimal sgstRate, BigDecimal sgstAmount,
            BigDecimal igstRate, BigDecimal igstAmount, BigDecimal lineTotal
    ) {}

    public record InvoiceDto(
            UUID id, String invoiceNumber, String financialYear, String documentType,
            UUID jobId, UUID customerId, String companyNameSnapshot, String companyAddressSnapshot,
            String companyGstinSnapshot, String customerNameSnapshot, String customerAddressSnapshot,
            String customerGstinSnapshot, String placeOfSupplyState, boolean interState,
            LocalDate invoiceDate, LocalDate dueDate, BigDecimal subtotalAmount, BigDecimal discountAmount,
            BigDecimal taxableAmount, BigDecimal cgstAmount, BigDecimal sgstAmount, BigDecimal igstAmount,
            BigDecimal totalTaxAmount, BigDecimal totalAmount, BigDecimal paidAmount, BigDecimal balanceAmount,
            String status, String einvoiceStatus, String einvoiceIrn, String notes, String terms,
            List<InvoiceItemDto> items, Instant createdAt
    ) {}

    @RestController
    @RequestMapping("/api/invoices")
    @Tag(name = "Invoices & GST Billing")
    public static class InvoiceController {
        private final InvoiceService service;

        public InvoiceController(InvoiceService service) {
            this.service = service;
        }

        @GetMapping
        public ApiResponse<PageResponse<InvoiceDto>> list(
                @RequestParam(required = false) String status,
                @RequestParam(required = false) UUID customerId,
                @RequestParam(required = false) String q,
                @RequestParam(defaultValue = "0") int page,
                @RequestParam(defaultValue = "20") int size
        ) {
            return ApiResponse.ok(service.search(status, customerId, q, page, size));
        }

        @GetMapping("/{id}")
        public ApiResponse<InvoiceDto> get(@PathVariable UUID id) {
            return ApiResponse.ok(service.get(id));
        }

        @PostMapping
        @PreAuthorize("hasAnyRole('COMPANY_OWNER','ADMIN')")
        public ApiResponse<InvoiceDto> create(@Valid @RequestBody CreateInvoiceRequest req) {
            return ApiResponse.ok("Invoice created.", service.create(req));
        }

        @PostMapping("/from-job/{jobId}")
        @PreAuthorize("hasAnyRole('COMPANY_OWNER','ADMIN','DISPATCHER')")
        public ApiResponse<InvoiceDto> fromJob(@PathVariable UUID jobId) {
            return ApiResponse.ok("Invoice generated from job.", service.generateFromJob(jobId));
        }

        @PatchMapping("/{id}/issue")
        @PreAuthorize("hasAnyRole('COMPANY_OWNER','ADMIN')")
        public ApiResponse<InvoiceDto> issue(@PathVariable UUID id) {
            return ApiResponse.ok("Invoice issued.", service.issueInvoice(id));
        }

        @PostMapping("/{id}/send")
        @PreAuthorize("hasAnyRole('COMPANY_OWNER','ADMIN')")
        public ApiResponse<InvoiceDto> send(@PathVariable UUID id) {
            return ApiResponse.ok("Invoice notification sent.", service.sendToCustomer(id));
        }

        @GetMapping("/{id}/pdf")
        public ResponseEntity<byte[]> pdf(@PathVariable UUID id) {
            InvoiceDto inv = service.get(id);
            byte[] bytes = service.generatePdf(id);
            String filename = inv.invoiceNumber().replace('/', '-') + ".pdf";
            return ResponseEntity.ok()
                    .contentType(MediaType.APPLICATION_PDF)
                    .header(HttpHeaders.CONTENT_DISPOSITION, "attachment; filename=\"" + filename + "\"")
                    .body(bytes);
        }
    }
}
