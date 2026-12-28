package com.taskorbit.security;

import com.taskorbit.common.ApiException;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;

import java.util.UUID;

public final class TenantContext {
    private TenantContext() {}

    public static AuthPrincipal currentUser() {
        Authentication auth = SecurityContextHolder.getContext().getAuthentication();
        if (auth == null || !(auth.getPrincipal() instanceof AuthPrincipal principal)) {
            throw ApiException.unauthorized("Authentication required.");
        }
        return principal;
    }

    public static AuthPrincipal currentUserOrNull() {
        Authentication auth = SecurityContextHolder.getContext().getAuthentication();
        if (auth != null && auth.getPrincipal() instanceof AuthPrincipal principal) {
            return principal;
        }
        return null;
    }

    public static UUID requireCompanyId() {
        AuthPrincipal user = currentUser();
        if (user.companyId() == null) {
            throw ApiException.forbidden("This operation requires a company workspace context.");
        }
        return user.companyId();
    }

    public static UUID currentCompanyIdOrNull() {
        AuthPrincipal user = currentUserOrNull();
        return user != null ? user.companyId() : null;
    }

    public static UUID requireUserId() {
        return currentUser().userId();
    }

    public static void assertTenantAccess(UUID recordCompanyId) {
        AuthPrincipal user = currentUser();
        if (user.isSuperAdmin()) {
            return;
        }
        if (user.companyId() == null || !user.companyId().equals(recordCompanyId)) {
            throw ApiException.forbidden("Cross-tenant access denied.");
        }
    }

    public static void assertRole(String... allowedRoles) {
        AuthPrincipal user = currentUser();
        for (String r : allowedRoles) {
            if (user.hasRole(r)) {
                return;
            }
        }
        throw ApiException.forbidden("You do not have the required role for this action.");
    }
}
