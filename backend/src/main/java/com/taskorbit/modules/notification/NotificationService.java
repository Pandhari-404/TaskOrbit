package com.taskorbit.modules.notification;

import com.taskorbit.common.ApiException;
import com.taskorbit.common.ApiResponse;
import com.taskorbit.domain.entity.Notification;
import com.taskorbit.domain.entity.NotificationTemplate;
import com.taskorbit.domain.repository.NotificationRepository;
import com.taskorbit.domain.repository.NotificationTemplateRepository;
import com.taskorbit.security.TenantContext;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.mail.SimpleMailMessage;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.messaging.simp.SimpMessagingTemplate;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.*;

import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.UUID;

@Service
public class NotificationService {

    private static final Logger log = LoggerFactory.getLogger(NotificationService.class);

    private final NotificationRepository notificationRepository;
    private final NotificationTemplateRepository templateRepository;
    private final SimpMessagingTemplate messagingTemplate;
    private final JavaMailSender mailSender;
    private final boolean mailEnabled;
    private final String mailFrom;
    private final boolean whatsappEnabled;
    private final String whatsappPhoneNumberId;

    public NotificationService(
            NotificationRepository notificationRepository,
            NotificationTemplateRepository templateRepository,
            @Autowired(required = false) SimpMessagingTemplate messagingTemplate,
            @Autowired(required = false) JavaMailSender mailSender,
            @Value("${taskorbit.mail.enabled:false}") boolean mailEnabled,
            @Value("${taskorbit.mail.from:noreply@taskorbit.in}") String mailFrom,
            @Value("${taskorbit.whatsapp.enabled:false}") boolean whatsappEnabled,
            @Value("${taskorbit.whatsapp.phone-number-id:}") String whatsappPhoneNumberId
    ) {
        this.notificationRepository = notificationRepository;
        this.templateRepository = templateRepository;
        this.messagingTemplate = messagingTemplate;
        this.mailSender = mailSender;
        this.mailEnabled = mailEnabled;
        this.mailFrom = mailFrom;
        this.whatsappEnabled = whatsappEnabled;
        this.whatsappPhoneNumberId = whatsappPhoneNumberId;
    }

    public NotificationDto notifyUser(UUID companyId, UUID userId, String type, String title, String message,
                                      String entityType, UUID entityId) {
        Notification n = new Notification();
        n.setCompanyId(companyId);
        n.setUserId(userId);
        n.setType(type);
        n.setChannel("IN_APP");
        n.setTitle(title);
        n.setMessage(message);
        n.setEntityType(entityType);
        n.setEntityId(entityId);
        n.setDeliveryStatus("DELIVERED");
        n = notificationRepository.save(n);
        NotificationDto dto = NotificationDto.from(n);
        if (messagingTemplate != null && userId != null) {
            try {
                messagingTemplate.convertAndSend("/topic/user." + userId, dto);
            } catch (Exception ex) {
                log.debug("WebSocket broadcast skipped: {}", ex.getMessage());
            }
        }
        return dto;
    }

    public void broadcastCompanyEvent(UUID companyId, String eventType, Object payload) {
        if (messagingTemplate != null && companyId != null) {
            try {
                messagingTemplate.convertAndSend("/topic/company." + companyId, Map.of(
                        "eventType", eventType,
                        "payload", payload,
                        "timestamp", Instant.now().toString()
                ));
            } catch (Exception ex) {
                log.debug("Company WS event skipped: {}", ex.getMessage());
            }
        }
    }

    public String sendEmail(String to, String subject, String body) {
        if (!mailEnabled || mailSender == null || to == null || to.isBlank()) {
            log.info("[EMAIL-DEV-LOG] to={} subject={}", to, subject);
            return "NOT_CONFIGURED";
        }
        try {
            SimpleMailMessage msg = new SimpleMailMessage();
            msg.setFrom(mailFrom);
            msg.setTo(to);
            msg.setSubject(subject);
            msg.setText(body);
            mailSender.send(msg);
            return "SENT";
        } catch (Exception ex) {
            log.warn("Failed to send email to {}: {}", to, ex.getMessage());
            return "FAILED";
        }
    }

    public String sendWhatsAppTemplate(String recipientPhone, String templateName, List<String> params, boolean customerOptedIn) {
        if (!customerOptedIn) {
            return "SKIPPED_NO_OPT_IN";
        }
        if (!whatsappEnabled || whatsappPhoneNumberId.isBlank()) {
            log.info("[WHATSAPP-NOT-CONFIGURED] phone={} template={} params={}", recipientPhone, templateName, params);
            return "NOT_CONFIGURED";
        }
        // Integration point for Meta WhatsApp Business Cloud API (POST /{phoneNumberId}/messages)
        // Requires approved template name and valid WHATSAPP_ACCESS_TOKEN.
        log.info("[WHATSAPP-QUEUED] phone={} template={}", recipientPhone, templateName);
        return "QUEUED";
    }

    public List<NotificationDto> myNotifications() {
        UUID userId = TenantContext.requireUserId();
        return notificationRepository.findTop50ByUserIdOrderByCreatedAtDesc(userId)
                .stream().map(NotificationDto::from).toList();
    }

    public long unreadCount() {
        return notificationRepository.countByUserIdAndReadFlagFalse(TenantContext.requireUserId());
    }

    @Transactional
    public void markRead(UUID id) {
        Notification n = notificationRepository.findByIdAndUserId(id, TenantContext.requireUserId())
                .orElseThrow(() -> ApiException.notFound("Notification not found."));
        n.setReadFlag(true);
        notificationRepository.save(n);
    }

    @Transactional
    public void markAllRead() {
        UUID userId = TenantContext.requireUserId();
        var list = notificationRepository.findTop50ByUserIdOrderByCreatedAtDesc(userId);
        list.forEach(n -> n.setReadFlag(true));
        notificationRepository.saveAll(list);
    }

    public List<TemplateDto> listTemplates() {
        return templateRepository.findByCompanyIdOrderByEventTypeAsc(TenantContext.requireCompanyId())
                .stream().map(TemplateDto::from).toList();
    }

    @Transactional
    public TemplateDto upsertTemplate(TemplateRequest req) {
        UUID companyId = TenantContext.requireCompanyId();
        NotificationTemplate t = templateRepository
                .findByCompanyIdAndEventTypeAndChannel(companyId, req.eventType().toUpperCase(), req.channel().toUpperCase())
                .orElseGet(NotificationTemplate::new);
        t.setCompanyId(companyId);
        t.setEventType(req.eventType().toUpperCase());
        t.setChannel(req.channel().toUpperCase());
        t.setTemplateName(req.templateName());
        t.setSubject(req.subject());
        t.setBodyTemplate(req.bodyTemplate());
        t.setProviderTemplateId(req.providerTemplateId());
        t.setActive(req.active());
        t.setUpdatedAt(Instant.now());
        return TemplateDto.from(templateRepository.save(t));
    }

    public Map<String, Object> integrationStatus() {
        return Map.of(
                "inApp", true,
                "emailConfigured", mailEnabled,
                "whatsappConfigured", whatsappEnabled && !whatsappPhoneNumberId.isBlank()
        );
    }

    public record NotificationDto(
            UUID id, String type, String channel, String title, String message,
            String entityType, UUID entityId, boolean readFlag, String deliveryStatus, Instant createdAt
    ) {
        static NotificationDto from(Notification n) {
            return new NotificationDto(n.getId(), n.getType(), n.getChannel(), n.getTitle(), n.getMessage(),
                    n.getEntityType(), n.getEntityId(), n.isReadFlag(), n.getDeliveryStatus(), n.getCreatedAt());
        }
    }

    public record TemplateRequest(
            @NotBlank String eventType, @NotBlank String channel, @NotBlank String templateName,
            String subject, @NotBlank String bodyTemplate, String providerTemplateId, boolean active
    ) {}

    public record TemplateDto(
            UUID id, String eventType, String channel, String templateName, String subject,
            String bodyTemplate, String providerTemplateId, boolean active, Instant updatedAt
    ) {
        static TemplateDto from(NotificationTemplate t) {
            return new TemplateDto(t.getId(), t.getEventType(), t.getChannel(), t.getTemplateName(),
                    t.getSubject(), t.getBodyTemplate(), t.getProviderTemplateId(), t.isActive(), t.getUpdatedAt());
        }
    }

    @RestController
    @RequestMapping("/api/notifications")
    @Tag(name = "Notifications")
    public static class NotificationController {
        private final NotificationService notificationService;

        public NotificationController(NotificationService notificationService) {
            this.notificationService = notificationService;
        }

        @GetMapping
        public ApiResponse<List<NotificationDto>> listMine() {
            return ApiResponse.ok(notificationService.myNotifications());
        }

        @GetMapping("/unread-count")
        public ApiResponse<Map<String, Long>> unread() {
            return ApiResponse.ok(Map.of("count", notificationService.unreadCount()));
        }

        @PatchMapping("/{id}/read")
        public ApiResponse<Void> markRead(@PathVariable UUID id) {
            notificationService.markRead(id);
            return ApiResponse.message("Notification marked as read.");
        }

        @PostMapping("/mark-all-read")
        public ApiResponse<Void> markAllRead() {
            notificationService.markAllRead();
            return ApiResponse.message("All notifications marked as read.");
        }

        @GetMapping("/templates")
        @PreAuthorize("hasAnyRole('COMPANY_OWNER','ADMIN')")
        public ApiResponse<List<TemplateDto>> templates() {
            return ApiResponse.ok(notificationService.listTemplates());
        }

        @PutMapping("/templates")
        @PreAuthorize("hasAnyRole('COMPANY_OWNER','ADMIN')")
        public ApiResponse<TemplateDto> saveTemplate(@Valid @RequestBody TemplateRequest req) {
            return ApiResponse.ok("Template saved.", notificationService.upsertTemplate(req));
        }

        @GetMapping("/channels/status")
        public ApiResponse<Map<String, Object>> channelsStatus() {
            return ApiResponse.ok(notificationService.integrationStatus());
        }
    }
}
