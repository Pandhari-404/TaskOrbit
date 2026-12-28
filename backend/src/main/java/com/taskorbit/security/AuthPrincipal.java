package com.taskorbit.security;

import java.util.Set;
import java.util.UUID;

public record AuthPrincipal(
        UUID userId,
        UUID companyId,
        String email,
        String fullName,
        Set<String> roles
) {
    public boolean hasRole(String role) {
        return roles != null && roles.contains(role);
    }

    public boolean isSuperAdmin() {
        return hasRole("SUPER_ADMIN");
    }

    public boolean isCompanyAdminOrOwner() {
        return hasRole("COMPANY_OWNER") || hasRole("ADMIN");
    }

    public boolean isStaff() {
        return hasRole("COMPANY_OWNER") || hasRole("ADMIN") || hasRole("DISPATCHER");
    }
}
