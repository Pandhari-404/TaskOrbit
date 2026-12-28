package com.taskorbit.modules.audit;

import com.taskorbit.common.ApiResponse;
import com.taskorbit.common.PageResponse;
import com.taskorbit.domain.entity.AuditLog;
import com.taskorbit.domain.repository.AuditLogRepository;
import com.taskorbit.security.AuthPrincipal;
import com.taskorbit.security.TenantContext;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.springframework.data.domain.PageRequest;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.stereotype.Service;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.time.Instant;
import java.util.UUID;

@Service
public class AuditService {

    private final AuditLogRepository auditLogRepository;

    public AuditService(AuditLogRepository auditLogRepository) {
        this.auditLogRepository = auditLogRepository;
    }

    public void log(UUID companyId, String action, String entityType, String entityId, String details) {
        AuthPrincipal user = TenantContext.currentUserOrNull();
        AuditLog entry = new AuditLog();
        entry.setCompanyId(companyId != null ? companyId : (user != null ? user.companyId() : null));
        entry.setUserId(user != null ? user.userId() : null);
        entry.setUserEmail(user != null ? user.email() : "system");
        entry.setAction(action);
        entry.setEntityType(entityType);
        entry.setEntityId(entityId);
        entry.setDetails(details);
        auditLogRepository.save(entry);
    }

    public PageResponse<AuditLogDto> listCompanyLogs(UUID companyId, int page, int size) {
        var result = auditLogRepository.findByCompanyIdOrderByCreatedAtDesc(companyId, PageRequest.of(page, size));
        return PageResponse.from(result, AuditLogDto::from);
    }

    public PageResponse<AuditLogDto> listAllLogs(int page, int size) {
        var result = auditLogRepository.findAllByOrderByCreatedAtDesc(PageRequest.of(page, size));
        return PageResponse.from(result, AuditLogDto::from);
    }

    public record AuditLogDto(
            UUID id, UUID companyId, UUID userId, String userEmail,
            String action, String entityType, String entityId, String details, Instant createdAt
    ) {
        static AuditLogDto from(AuditLog a) {
            return new AuditLogDto(a.getId(), a.getCompanyId(), a.getUserId(), a.getUserEmail(),
                    a.getAction(), a.getEntityType(), a.getEntityId(), a.getDetails(), a.getCreatedAt());
        }
    }

    @RestController
    @RequestMapping("/api/audit-logs")
    @Tag(name = "Audit Logs")
    public static class AuditController {
        private final AuditService auditService;

        public AuditController(AuditService auditService) {
            this.auditService = auditService;
        }

        @GetMapping
        @PreAuthorize("hasAnyRole('COMPANY_OWNER','ADMIN','SUPER_ADMIN')")
        public ApiResponse<PageResponse<AuditLogDto>> list(
                @RequestParam(defaultValue = "0") int page,
                @RequestParam(defaultValue = "20") int size
        ) {
            AuthPrincipal user = TenantContext.currentUser();
            if (user.isSuperAdmin() && user.companyId() == null) {
                return ApiResponse.ok(auditService.listAllLogs(page, size));
            }
            return ApiResponse.ok(auditService.listCompanyLogs(TenantContext.requireCompanyId(), page, size));
        }
    }
}
