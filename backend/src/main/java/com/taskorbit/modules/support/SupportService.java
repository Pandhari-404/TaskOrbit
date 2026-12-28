package com.taskorbit.modules.support;

import com.taskorbit.common.ApiException;
import com.taskorbit.common.ApiResponse;
import com.taskorbit.common.MoneyUtil;
import com.taskorbit.domain.entity.SupportReply;
import com.taskorbit.domain.entity.SupportTicket;
import com.taskorbit.domain.repository.SupportReplyRepository;
import com.taskorbit.domain.repository.SupportTicketRepository;
import com.taskorbit.security.AuthPrincipal;
import com.taskorbit.security.TenantContext;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.*;

import java.time.Instant;
import java.util.List;
import java.util.Set;
import java.util.UUID;

@Service
public class SupportService {

    private final SupportTicketRepository ticketRepository;
    private final SupportReplyRepository replyRepository;

    public SupportService(SupportTicketRepository ticketRepository, SupportReplyRepository replyRepository) {
        this.ticketRepository = ticketRepository;
        this.replyRepository = replyRepository;
    }

    public List<TicketDto> listTickets() {
        AuthPrincipal user = TenantContext.currentUser();
        var list = user.isSuperAdmin()
                ? ticketRepository.findAllByOrderByCreatedAtDesc()
                : ticketRepository.findByCompanyIdOrderByCreatedAtDesc(TenantContext.requireCompanyId());
        return list.stream().map(this::toDto).toList();
    }

    @Transactional
    public TicketDto create(CreateTicketRequest req) {
        UUID companyId = TenantContext.requireCompanyId();
        SupportTicket t = new SupportTicket();
        t.setCompanyId(companyId);
        t.setTicketNumber(MoneyUtil.randomCode("SUP", 6));
        t.setCreatedById(TenantContext.requireUserId());
        t.setCategory(req.category().trim());
        t.setPriority(req.priority() != null ? req.priority().toUpperCase() : "MEDIUM");
        t.setSubject(req.subject().trim());
        t.setDescription(req.description().trim());
        t.setAttachmentId(req.attachmentId());
        t.setStatus("OPEN");
        return toDto(ticketRepository.save(t));
    }

    @Transactional
    public ReplyDto reply(UUID ticketId, ReplyRequest req) {
        SupportTicket t = findAccessible(ticketId);
        AuthPrincipal user = TenantContext.currentUser();
        SupportReply r = new SupportReply();
        r.setCompanyId(t.getCompanyId());
        r.setTicketId(t.getId());
        r.setAuthorUserId(user.userId());
        r.setAuthorName(user.fullName());
        r.setAuthorRole(user.roles().stream().findFirst().orElse("USER"));
        r.setMessage(req.message().trim());
        r = replyRepository.save(r);
        if (user.isSuperAdmin() && "OPEN".equals(t.getStatus())) {
            t.setStatus("IN_PROGRESS");
            ticketRepository.save(t);
        }
        return new ReplyDto(r.getId(), r.getAuthorName(), r.getAuthorRole(), r.getMessage(), r.getCreatedAt());
    }

    @Transactional
    public TicketDto updateStatus(UUID ticketId, String status) {
        if (!Set.of("OPEN", "IN_PROGRESS", "WAITING_FOR_RESPONSE", "RESOLVED", "CLOSED").contains(status.toUpperCase())) {
            throw ApiException.badRequest("Invalid ticket status.");
        }
        SupportTicket t = findAccessible(ticketId);
        t.setStatus(status.toUpperCase());
        return toDto(ticketRepository.save(t));
    }

    private SupportTicket findAccessible(UUID id) {
        AuthPrincipal user = TenantContext.currentUser();
        if (user.isSuperAdmin()) {
            return ticketRepository.findById(id).orElseThrow(() -> ApiException.notFound("Support ticket not found."));
        }
        return ticketRepository.findByIdAndCompanyId(id, TenantContext.requireCompanyId())
                .orElseThrow(() -> ApiException.notFound("Support ticket not found."));
    }

    private TicketDto toDto(SupportTicket t) {
        var replies = replyRepository.findByTicketIdOrderByCreatedAtAsc(t.getId()).stream()
                .map(r -> new ReplyDto(r.getId(), r.getAuthorName(), r.getAuthorRole(), r.getMessage(), r.getCreatedAt()))
                .toList();
        return new TicketDto(t.getId(), t.getCompanyId(), t.getTicketNumber(), t.getCategory(), t.getPriority(),
                t.getSubject(), t.getDescription(), t.getStatus(), replies, t.getCreatedAt(), t.getUpdatedAt());
    }

    public record CreateTicketRequest(@NotBlank String category, String priority, @NotBlank String subject, @NotBlank String description, UUID attachmentId) {}
    public record ReplyRequest(@NotBlank String message) {}
    public record ReplyDto(UUID id, String authorName, String authorRole, String message, Instant createdAt) {}
    public record TicketDto(
            UUID id, UUID companyId, String ticketNumber, String category, String priority,
            String subject, String description, String status, List<ReplyDto> replies,
            Instant createdAt, Instant updatedAt
    ) {}

    @RestController
    @RequestMapping("/api/support")
    @Tag(name = "Help & Support")
    public static class SupportController {
        private final SupportService service;

        public SupportController(SupportService service) {
            this.service = service;
        }

        @GetMapping("/tickets")
        public ApiResponse<List<TicketDto>> list() {
            return ApiResponse.ok(service.listTickets());
        }

        @PostMapping("/tickets")
        public ApiResponse<TicketDto> create(@Valid @RequestBody CreateTicketRequest req) {
            return ApiResponse.ok("Support ticket created.", service.create(req));
        }

        @PostMapping("/tickets/{id}/replies")
        public ApiResponse<ReplyDto> reply(@PathVariable UUID id, @Valid @RequestBody ReplyRequest req) {
            return ApiResponse.ok("Reply posted.", service.reply(id, req));
        }

        @PatchMapping("/tickets/{id}/status")
        @PreAuthorize("hasAnyRole('SUPER_ADMIN','COMPANY_OWNER','ADMIN')")
        public ApiResponse<TicketDto> status(@PathVariable UUID id, @RequestParam String status) {
            return ApiResponse.ok("Ticket status updated.", service.updateStatus(id, status));
        }
    }
}
