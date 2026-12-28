package com.taskorbit.modules.payment;

import com.taskorbit.common.ApiException;
import com.taskorbit.common.ApiResponse;
import com.taskorbit.common.MoneyUtil;
import com.taskorbit.common.PageResponse;
import com.taskorbit.domain.entity.Customer;
import com.taskorbit.domain.entity.Invoice;
import com.taskorbit.domain.entity.Payment;
import com.taskorbit.domain.entity.PaymentTransaction;
import com.taskorbit.domain.repository.CustomerRepository;
import com.taskorbit.domain.repository.InvoiceRepository;
import com.taskorbit.domain.repository.PaymentRepository;
import com.taskorbit.domain.repository.PaymentTransactionRepository;
import com.taskorbit.modules.audit.AuditService;
import com.taskorbit.modules.notification.NotificationService;
import com.taskorbit.security.TenantContext;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.*;

import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;
import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.time.Instant;
import java.util.HexFormat;
import java.util.List;
import java.util.Map;
import java.util.UUID;

@Service
public class PaymentService {

    private final PaymentRepository paymentRepository;
    private final PaymentTransactionRepository txRepository;
    private final InvoiceRepository invoiceRepository;
    private final CustomerRepository customerRepository;
    private final NotificationService notificationService;
    private final AuditService auditService;
    private final boolean razorpayEnabled;
    private final String razorpayKeyId;
    private final String razorpayKeySecret;
    private final String razorpayWebhookSecret;

    public PaymentService(
            PaymentRepository paymentRepository,
            PaymentTransactionRepository txRepository,
            InvoiceRepository invoiceRepository,
            CustomerRepository customerRepository,
            NotificationService notificationService,
            AuditService auditService,
            @Value("${taskorbit.razorpay.enabled:false}") boolean razorpayEnabled,
            @Value("${taskorbit.razorpay.key-id:}") String razorpayKeyId,
            @Value("${taskorbit.razorpay.key-secret:}") String razorpayKeySecret,
            @Value("${taskorbit.razorpay.webhook-secret:}") String razorpayWebhookSecret
    ) {
        this.paymentRepository = paymentRepository;
        this.txRepository = txRepository;
        this.invoiceRepository = invoiceRepository;
        this.customerRepository = customerRepository;
        this.notificationService = notificationService;
        this.auditService = auditService;
        this.razorpayEnabled = razorpayEnabled;
        this.razorpayKeyId = razorpayKeyId;
        this.razorpayKeySecret = razorpayKeySecret;
        this.razorpayWebhookSecret = razorpayWebhookSecret;
    }

    /**
     * Constant-time HMAC-SHA256 verification helper for Razorpay payment signatures.
     */
    public static boolean verifyHmacSha256(String payload, String signature, String secret) {
        if (payload == null || signature == null || secret == null || secret.isBlank()) return false;
        try {
            Mac mac = Mac.getInstance("HmacSHA256");
            mac.init(new SecretKeySpec(secret.getBytes(StandardCharsets.UTF_8), "HmacSHA256"));
            String expected = HexFormat.of().formatHex(mac.doFinal(payload.getBytes(StandardCharsets.UTF_8)));
            return MessageDigest.isEqual(
                    expected.getBytes(StandardCharsets.UTF_8),
                    signature.trim().toLowerCase().getBytes(StandardCharsets.UTF_8)
            );
        } catch (Exception e) {
            return false;
        }
    }

    public PageResponse<PaymentDto> list(int page, int size) {
        UUID companyId = TenantContext.requireCompanyId();
        var res = paymentRepository.findByCompanyId(companyId, PageRequest.of(page, size, Sort.by(Sort.Direction.DESC, "createdAt")));
        return PageResponse.from(res, this::toDto);
    }

    @Transactional
    public PaymentOrderDto createOrder(CreateOrderRequest req) {
        UUID companyId = TenantContext.requireCompanyId();
        if (req.idempotencyKey() != null && !req.idempotencyKey().isBlank()) {
            var existing = paymentRepository.findByIdempotencyKey(req.idempotencyKey().trim());
            if (existing.isPresent()) {
                Payment p = existing.get();
                return new PaymentOrderDto(p.getId(), p.getGatewayOrderId(), p.getAmountInr(), p.getCurrency(),
                        p.getGatewayProvider(), razorpayEnabled ? razorpayKeyId : "TEST_SIMULATION", !razorpayEnabled);
            }
        }
        Invoice inv = invoiceRepository.findByIdAndCompanyId(req.invoiceId(), companyId)
                .orElseThrow(() -> ApiException.notFound("Invoice not found."));
        BigDecimal amount = (req.amountInr() != null && req.amountInr().compareTo(BigDecimal.ZERO) > 0)
                ? MoneyUtil.round(req.amountInr()) : inv.getBalanceAmount();
        if (amount.compareTo(BigDecimal.ZERO) <= 0) {
            throw ApiException.badRequest("Invoice has no remaining balance to collect.");
        }
        if (amount.compareTo(inv.getBalanceAmount()) > 0) {
            throw ApiException.badRequest("Payment amount cannot exceed invoice balance of INR " + inv.getBalanceAmount());
        }

        String orderId = "order_TO_" + UUID.randomUUID().toString().replace("-", "").substring(0, 14);
        Payment p = new Payment();
        p.setCompanyId(companyId);
        p.setInvoiceId(inv.getId());
        p.setCustomerId(inv.getCustomerId());
        p.setReceiptNumber(MoneyUtil.randomCode("RCP", 6));
        p.setAmountInr(amount);
        p.setCurrency("INR");
        p.setPaymentMethod(req.paymentMethod() != null ? req.paymentMethod().toUpperCase() : "UPI");
        p.setGatewayProvider(razorpayEnabled ? "RAZORPAY" : "RAZORPAY_TEST_SIM");
        p.setGatewayOrderId(orderId);
        p.setStatus("PENDING");
        p.setIdempotencyKey(req.idempotencyKey() != null && !req.idempotencyKey().isBlank() ? req.idempotencyKey().trim() : null);
        p.setRecordedByUserId(TenantContext.requireUserId());
        p = paymentRepository.save(p);

        recordTx(p, "ORDER_CREATED", orderId, amount, "PENDING", false, "Order initialized");
        return new PaymentOrderDto(p.getId(), orderId, amount, "INR", p.getGatewayProvider(),
                razorpayEnabled ? razorpayKeyId : "TEST_SIMULATION", !razorpayEnabled);
    }

    @Transactional
    public PaymentDto verifyGatewayPayment(VerifyPaymentRequest req) {
        UUID companyId = TenantContext.requireCompanyId();
        Payment p = paymentRepository.findByGatewayOrderId(req.razorpayOrderId())
                .orElseThrow(() -> ApiException.notFound("Payment order not found."));
        if (!p.getCompanyId().equals(companyId)) {
            throw ApiException.forbidden("Cross-tenant payment verification denied.");
        }
        if ("PAID".equals(p.getStatus())) {
            // Idempotent return — prevent duplicate payment processing
            return toDto(p);
        }

        boolean verified;
        if (razorpayEnabled && !razorpayKeySecret.isBlank()) {
            String payload = req.razorpayOrderId() + "|" + req.razorpayPaymentId();
            verified = verifyHmacSha256(payload, req.razorpaySignature(), razorpayKeySecret);
            if (!verified) {
                p.setStatus("FAILED");
                paymentRepository.save(p);
                recordTx(p, "SIGNATURE_FAILED", req.razorpayPaymentId(), p.getAmountInr(), "FAILED", false, "Invalid HMAC signature");
                throw ApiException.badRequest("Payment signature verification failed.");
            }
        } else {
            // Explicitly scoped test simulation mode when Razorpay keys are not configured
            if (!"RAZORPAY_TEST_SIM".equals(p.getGatewayProvider())) {
                throw ApiException.badRequest("Razorpay credentials are not configured on this server.");
            }
            verified = req.razorpayPaymentId() != null && req.razorpayPaymentId().startsWith("pay_sim_");
            if (!verified) {
                throw ApiException.badRequest("Invalid simulated test payment reference.");
            }
        }

        p.setGatewayPaymentId(req.razorpayPaymentId());
        p.setStatus("PAID");
        p.setPaidAt(Instant.now());
        p = paymentRepository.save(p);
        applyToInvoice(p);
        recordTx(p, "PAYMENT_VERIFIED", req.razorpayPaymentId(), p.getAmountInr(), "PAID", true, "Verified on server");
        auditService.log(companyId, "PAYMENT_VERIFIED", "PAYMENT", p.getId().toString(),
                "Verified " + p.getReceiptNumber() + " INR " + p.getAmountInr());
        return toDto(p);
    }

    @Transactional
    public PaymentDto recordCashPayment(CashPaymentRequest req) {
        UUID companyId = TenantContext.requireCompanyId();
        Invoice inv = invoiceRepository.findByIdAndCompanyId(req.invoiceId(), companyId)
                .orElseThrow(() -> ApiException.notFound("Invoice not found."));
        BigDecimal amount = MoneyUtil.round(req.amountInr());
        if (amount.compareTo(BigDecimal.ZERO) <= 0 || amount.compareTo(inv.getBalanceAmount()) > 0) {
            throw ApiException.badRequest("Amount must be between INR 0.01 and balance due INR " + inv.getBalanceAmount());
        }
        Payment p = new Payment();
        p.setCompanyId(companyId);
        p.setInvoiceId(inv.getId());
        p.setCustomerId(inv.getCustomerId());
        p.setReceiptNumber(MoneyUtil.randomCode("RCP", 6));
        p.setAmountInr(amount);
        p.setCurrency("INR");
        p.setPaymentMethod(req.paymentMethod() != null ? req.paymentMethod().toUpperCase() : "CASH");
        p.setGatewayProvider("INTERNAL");
        p.setStatus("PAID");
        p.setReferenceNote(req.referenceNote());
        p.setRecordedByUserId(TenantContext.requireUserId());
        p.setPaidAt(Instant.now());
        p = paymentRepository.save(p);
        applyToInvoice(p);
        recordTx(p, "CASH_RECORDED", p.getReceiptNumber(), amount, "PAID", true, req.referenceNote());
        auditService.log(companyId, "CASH_PAYMENT_RECORDED", "PAYMENT", p.getId().toString(),
                "Recorded INR " + amount + " via " + p.getPaymentMethod());
        return toDto(p);
    }

    @Transactional
    public PaymentDto refund(UUID paymentId, String reason) {
        UUID companyId = TenantContext.requireCompanyId();
        Payment p = paymentRepository.findByIdAndCompanyId(paymentId, companyId)
                .orElseThrow(() -> ApiException.notFound("Payment not found."));
        if (!"PAID".equals(p.getStatus())) {
            throw ApiException.badRequest("Only paid transactions can be refunded.");
        }
        p.setStatus("REFUNDED");
        p.setReferenceNote((p.getReferenceNote() != null ? p.getReferenceNote() + " | " : "") + "Refund: " + reason);
        p = paymentRepository.save(p);
        Invoice inv = invoiceRepository.findById(p.getInvoiceId()).orElse(null);
        if (inv != null) {
            inv.setPaidAmount(MoneyUtil.round(inv.getPaidAmount().subtract(p.getAmountInr()).max(BigDecimal.ZERO)));
            inv.setBalanceAmount(MoneyUtil.round(inv.getTotalAmount().subtract(inv.getPaidAmount()).max(BigDecimal.ZERO)));
            inv.setStatus(inv.getPaidAmount().compareTo(BigDecimal.ZERO) > 0 ? "PARTIALLY_PAID" : "ISSUED");
            invoiceRepository.save(inv);
        }
        recordTx(p, "REFUNDED", p.getGatewayPaymentId(), p.getAmountInr(), "REFUNDED", true, reason);
        return toDto(p);
    }

    @Transactional
    public void handleRazorpayWebhook(String rawBody, String signatureHeader) {
        if (razorpayWebhookSecret.isBlank()) {
            throw ApiException.badRequest("Webhook secret is not configured.");
        }
        if (!verifyHmacSha256(rawBody, signatureHeader, razorpayWebhookSecret)) {
            throw ApiException.unauthorized("Invalid webhook signature.");
        }
        // Webhook signature verified; idempotent event logging hook.
    }

    public Map<String, Object> gatewayStatus() {
        return Map.of(
                "razorpayConfigured", razorpayEnabled && !razorpayKeyId.isBlank(),
                "mode", razorpayEnabled ? "RAZORPAY_TEST" : "LOCAL_SIMULATION",
                "upiSupported", true,
                "cashSupported", true
        );
    }

    private void applyToInvoice(Payment p) {
        Invoice inv = invoiceRepository.findById(p.getInvoiceId()).orElse(null);
        if (inv == null) return;
        BigDecimal paid = MoneyUtil.round(inv.getPaidAmount().add(p.getAmountInr()));
        inv.setPaidAmount(paid);
        BigDecimal balance = MoneyUtil.round(inv.getTotalAmount().subtract(paid).max(BigDecimal.ZERO));
        inv.setBalanceAmount(balance);
        inv.setStatus(balance.compareTo(BigDecimal.ZERO) <= 0 ? "PAID" : "PARTIALLY_PAID");
        invoiceRepository.save(inv);
        Customer c = customerRepository.findById(inv.getCustomerId()).orElse(null);
        if (c != null && c.getUserId() != null) {
            notificationService.notifyUser(inv.getCompanyId(), c.getUserId(), "PAYMENT_SUCCESS",
                    "Payment Received: " + p.getReceiptNumber(),
                    "INR " + p.getAmountInr() + " received for invoice " + inv.getInvoiceNumber(), "PAYMENT", p.getId());
        }
    }

    private void recordTx(Payment p, String eventType, String eventId, BigDecimal amount, String status, boolean verified, String note) {
        PaymentTransaction tx = new PaymentTransaction();
        tx.setCompanyId(p.getCompanyId());
        tx.setPaymentId(p.getId());
        tx.setEventType(eventType);
        tx.setGatewayEventId(eventId);
        tx.setAmountInr(amount);
        tx.setStatus(status);
        tx.setSignatureVerified(verified);
        tx.setPayloadSummary(note);
        txRepository.save(tx);
    }

    private PaymentDto toDto(Payment p) {
        String invNo = invoiceRepository.findById(p.getInvoiceId()).map(Invoice::getInvoiceNumber).orElse("");
        String custName = customerRepository.findById(p.getCustomerId()).map(Customer::getFullName).orElse("");
        return new PaymentDto(p.getId(), p.getInvoiceId(), invNo, p.getCustomerId(), custName,
                p.getReceiptNumber(), p.getAmountInr(), p.getCurrency(), p.getPaymentMethod(),
                p.getGatewayProvider(), p.getGatewayOrderId(), p.getGatewayPaymentId(),
                p.getStatus(), p.getReferenceNote(), p.getPaidAt(), p.getCreatedAt());
    }

    public record CreateOrderRequest(@NotNull UUID invoiceId, BigDecimal amountInr, String paymentMethod, String idempotencyKey) {}
    public record VerifyPaymentRequest(@NotBlank String razorpayOrderId, @NotBlank String razorpayPaymentId, String razorpaySignature) {}
    public record CashPaymentRequest(@NotNull UUID invoiceId, @NotNull BigDecimal amountInr, String paymentMethod, String referenceNote) {}
    public record RefundRequest(@NotBlank String reason) {}

    public record PaymentOrderDto(UUID paymentId, String orderId, BigDecimal amountInr, String currency, String provider, String keyId, boolean simulationMode) {}

    public record PaymentDto(
            UUID id, UUID invoiceId, String invoiceNumber, UUID customerId, String customerName,
            String receiptNumber, BigDecimal amountInr, String currency, String paymentMethod,
            String gatewayProvider, String gatewayOrderId, String gatewayPaymentId,
            String status, String referenceNote, Instant paidAt, Instant createdAt
    ) {}

    @RestController
    @RequestMapping("/api/payments")
    @Tag(name = "Payments (Razorpay & Cash)")
    public static class PaymentController {
        private final PaymentService service;

        public PaymentController(PaymentService service) {
            this.service = service;
        }

        @GetMapping
        @PreAuthorize("hasAnyRole('COMPANY_OWNER','ADMIN','DISPATCHER')")
        public ApiResponse<PageResponse<PaymentDto>> list(
                @RequestParam(defaultValue = "0") int page,
                @RequestParam(defaultValue = "20") int size
        ) {
            return ApiResponse.ok(service.list(page, size));
        }

        @GetMapping("/gateway-status")
        public ApiResponse<Map<String, Object>> status() {
            return ApiResponse.ok(service.gatewayStatus());
        }

        @PostMapping("/orders")
        public ApiResponse<PaymentOrderDto> createOrder(@Valid @RequestBody CreateOrderRequest req) {
            return ApiResponse.ok("Payment order created.", service.createOrder(req));
        }

        @PostMapping("/verify")
        public ApiResponse<PaymentDto> verify(@Valid @RequestBody VerifyPaymentRequest req) {
            return ApiResponse.ok("Payment verified.", service.verifyGatewayPayment(req));
        }

        @PostMapping("/cash")
        @PreAuthorize("hasAnyRole('COMPANY_OWNER','ADMIN','DISPATCHER','TECHNICIAN')")
        public ApiResponse<PaymentDto> cash(@Valid @RequestBody CashPaymentRequest req) {
            return ApiResponse.ok("Payment recorded.", service.recordCashPayment(req));
        }

        @PostMapping("/{id}/refund")
        @PreAuthorize("hasAnyRole('COMPANY_OWNER','ADMIN')")
        public ApiResponse<PaymentDto> refund(@PathVariable UUID id, @Valid @RequestBody RefundRequest req) {
            return ApiResponse.ok("Payment refunded.", service.refund(id, req.reason()));
        }

        @PostMapping("/webhooks/razorpay")
        public ApiResponse<Void> webhook(
                @RequestBody String rawBody,
                @RequestHeader(value = "X-Razorpay-Signature", required = false) String signature
        ) {
            service.handleRazorpayWebhook(rawBody, signature);
            return ApiResponse.message("Webhook processed.");
        }
    }
}
