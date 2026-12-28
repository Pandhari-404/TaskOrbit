package com.taskorbit.modules.auth;

import com.taskorbit.common.ApiException;
import com.taskorbit.common.ApiResponse;
import com.taskorbit.common.MoneyUtil;
import com.taskorbit.domain.entity.*;
import com.taskorbit.domain.repository.*;
import com.taskorbit.modules.audit.AuditService;
import com.taskorbit.modules.notification.NotificationService;
import com.taskorbit.modules.subscription.SubscriptionService;
import com.taskorbit.security.AuthPrincipal;
import com.taskorbit.security.JwtService;
import com.taskorbit.security.TenantContext;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.*;

import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

@Service
public class AuthService {

    private final CompanyRepository companyRepository;
    private final CompanySettingsRepository settingsRepository;
    private final UserAccountRepository userRepository;
    private final RoleRepository roleRepository;
    private final CustomerRepository customerRepository;
    private final RefreshTokenRepository refreshTokenRepository;
    private final PasswordResetTokenRepository resetTokenRepository;
    private final EmailVerificationTokenRepository verifyTokenRepository;
    private final SubscriptionService subscriptionService;
    private final NotificationService notificationService;
    private final AuditService auditService;
    private final JwtService jwtService;
    private final PasswordEncoder passwordEncoder;

    public AuthService(
            CompanyRepository companyRepository,
            CompanySettingsRepository settingsRepository,
            UserAccountRepository userRepository,
            RoleRepository roleRepository,
            CustomerRepository customerRepository,
            RefreshTokenRepository refreshTokenRepository,
            PasswordResetTokenRepository resetTokenRepository,
            EmailVerificationTokenRepository verifyTokenRepository,
            SubscriptionService subscriptionService,
            NotificationService notificationService,
            AuditService auditService,
            JwtService jwtService,
            PasswordEncoder passwordEncoder
    ) {
        this.companyRepository = companyRepository;
        this.settingsRepository = settingsRepository;
        this.userRepository = userRepository;
        this.roleRepository = roleRepository;
        this.customerRepository = customerRepository;
        this.refreshTokenRepository = refreshTokenRepository;
        this.resetTokenRepository = resetTokenRepository;
        this.verifyTokenRepository = verifyTokenRepository;
        this.subscriptionService = subscriptionService;
        this.notificationService = notificationService;
        this.auditService = auditService;
        this.jwtService = jwtService;
        this.passwordEncoder = passwordEncoder;
    }

    @Transactional
    public AuthResponse registerCompany(RegisterCompanyRequest req, HttpServletRequest httpReq) {
        String email = req.email().trim().toLowerCase();
        if (userRepository.existsByEmailIgnoreCase(email)) {
            throw ApiException.conflict("An account with this email address already exists.");
        }

        // 1. Create isolated company workspace
        String baseSlug = MoneyUtil.slugify(req.companyName());
        String slug = baseSlug;
        int suffix = 1;
        while (companyRepository.existsBySlug(slug)) {
            slug = baseSlug + "-" + suffix++;
        }

        Company company = new Company();
        company.setName(req.companyName().trim());
        company.setSlug(slug);
        company.setBusinessCategory(req.businessCategory().trim());
        company.setOwnerName(req.ownerName().trim());
        company.setEmail(email);
        company.setPhone(req.mobileNumber().trim());
        company.setGstin(req.gstin() != null && !req.gstin().isBlank() ? req.gstin().trim().toUpperCase() : null);
        company.setAddressLine(req.businessAddress().trim());
        company.setCity(req.city().trim());
        company.setState(req.state().trim());
        company.setPinCode(req.pinCode().trim());
        company.setStatus("ACTIVE");
        company.setOnboardingCompleted(false);
        company.setTrialEndsAt(Instant.now().plus(14, ChronoUnit.DAYS));
        company = companyRepository.save(company);

        // 2. Default company settings
        CompanySettings settings = new CompanySettings();
        settings.setCompanyId(company.getId());
        settings.setInvoicePrefix(buildPrefix(company.getName()));
        settings.setTaxRegistered(company.getGstin() != null);
        settings.setPlaceOfSupplyState(company.getState());
        settings.setServicePinCodes(company.getPinCode());
        settingsRepository.save(settings);

        // 3. Create owner user and assign COMPANY_OWNER role
        Role ownerRole = roleRepository.findByName("COMPANY_OWNER")
                .orElseGet(() -> roleRepository.save(new Role("COMPANY_OWNER", "Workspace owner")));
        UserAccount owner = new UserAccount();
        owner.setCompanyId(company.getId());
        owner.setFullName(req.ownerName().trim());
        owner.setEmail(email);
        owner.setPhone(req.mobileNumber().trim());
        owner.setPasswordHash(passwordEncoder.encode(req.password()));
        owner.setStatus("ACTIVE");
        owner.setEmailVerified(false);
        owner.setRoles(Set.of(ownerRole));
        owner.setLastLoginAt(Instant.now());
        owner = userRepository.save(owner);

        // 4. Start trial or selected subscription plan
        subscriptionService.createInitialTrial(company.getId(), req.planCode());

        // 5. Issue email verification token & welcome notification
        String verifyToken = jwtService.generateOpaqueToken();
        EmailVerificationToken vt = new EmailVerificationToken();
        vt.setUserId(owner.getId());
        vt.setTokenHash(jwtService.sha256Hex(verifyToken));
        vt.setExpiresAt(Instant.now().plus(24, ChronoUnit.HOURS));
        verifyTokenRepository.save(vt);

        notificationService.notifyUser(company.getId(), owner.getId(), "WELCOME",
                "Welcome to TaskOrbit!",
                "Your workspace \"" + company.getName() + "\" is ready. Complete onboarding to add services and technicians.",
                "COMPANY", company.getId());
        notificationService.sendEmail(email, "Verify your TaskOrbit account",
                "Welcome to TaskOrbit! Verification token: " + verifyToken);
        auditService.log(company.getId(), "COMPANY_REGISTERED", "COMPANY", company.getId().toString(),
                "Registered workspace " + company.getName());

        return issueTokens(owner, company, httpReq);
    }

    @Transactional
    public AuthResponse registerCustomer(RegisterCustomerRequest req, HttpServletRequest httpReq) {
        String email = req.email().trim().toLowerCase();
        if (userRepository.existsByEmailIgnoreCase(email)) {
            throw ApiException.conflict("An account with this email already exists.");
        }
        Company company = companyRepository.findBySlug(req.companySlug().trim())
                .orElseThrow(() -> ApiException.notFound("Service provider workspace not found."));
        if (!"ACTIVE".equalsIgnoreCase(company.getStatus())) {
            throw ApiException.badRequest("This service provider is not currently accepting registrations.");
        }
        Role customerRole = roleRepository.findByName("CUSTOMER")
                .orElseGet(() -> roleRepository.save(new Role("CUSTOMER", "End customer")));
        UserAccount user = new UserAccount();
        user.setCompanyId(company.getId());
        user.setFullName(req.fullName().trim());
        user.setEmail(email);
        user.setPhone(req.phone().trim());
        user.setPasswordHash(passwordEncoder.encode(req.password()));
        user.setStatus("ACTIVE");
        user.setEmailVerified(false);
        user.setRoles(Set.of(customerRole));
        user = userRepository.save(user);

        Customer customer = new Customer();
        customer.setCompanyId(company.getId());
        customer.setUserId(user.getId());
        customer.setFullName(req.fullName().trim());
        customer.setPhone(req.phone().trim());
        customer.setEmail(email);
        customer.setAddressLine(req.addressLine().trim());
        customer.setCity(req.city().trim());
        customer.setState(req.state().trim());
        customer.setPinCode(req.pinCode().trim());
        customer.setCustomerType("INDIVIDUAL");
        customerRepository.save(customer);

        return issueTokens(user, company, httpReq);
    }

    @Transactional
    public AuthResponse login(LoginRequest req, HttpServletRequest httpReq) {
        String email = req.email().trim().toLowerCase();
        UserAccount user = userRepository.findByEmailIgnoreCaseAndDeletedAtIsNull(email)
                .orElseThrow(() -> ApiException.unauthorized("Invalid email or password."));
        if (!passwordEncoder.matches(req.password(), user.getPasswordHash())) {
            throw ApiException.unauthorized("Invalid email or password.");
        }
        if (!"ACTIVE".equalsIgnoreCase(user.getStatus())) {
            throw ApiException.forbidden("Your account is " + user.getStatus().toLowerCase() + ". Contact your administrator.");
        }
        Company company = null;
        if (user.getCompanyId() != null) {
            company = companyRepository.findById(user.getCompanyId()).orElse(null);
            if (company != null && "SUSPENDED".equalsIgnoreCase(company.getStatus())) {
                throw ApiException.forbidden("This company workspace is currently suspended. Contact TaskOrbit support.");
            }
        }
        user.setLastLoginAt(Instant.now());
        userRepository.save(user);
        auditService.log(user.getCompanyId(), "LOGIN", "USER", user.getId().toString(), "User logged in: " + email);
        return issueTokens(user, company, httpReq);
    }

    @Transactional
    public AuthResponse refresh(RefreshRequest req, HttpServletRequest httpReq) {
        String hash = jwtService.sha256Hex(req.refreshToken());
        RefreshToken token = refreshTokenRepository.findByTokenHash(hash)
                .orElseThrow(() -> ApiException.unauthorized("Invalid refresh token."));
        if (token.isRevoked() || token.getExpiresAt().isBefore(Instant.now())) {
            throw ApiException.unauthorized("Refresh token has expired. Please log in again.");
        }
        UserAccount user = userRepository.findById(token.getUserId())
                .orElseThrow(() -> ApiException.unauthorized("User account not found."));
        if (!"ACTIVE".equalsIgnoreCase(user.getStatus())) {
            throw ApiException.forbidden("Account is not active.");
        }
        // Rotate refresh token
        token.setRevoked(true);
        refreshTokenRepository.save(token);
        Company company = user.getCompanyId() != null ? companyRepository.findById(user.getCompanyId()).orElse(null) : null;
        return issueTokens(user, company, httpReq);
    }

    @Transactional
    public void logout(String refreshToken) {
        if (refreshToken != null && !refreshToken.isBlank()) {
            refreshTokenRepository.findByTokenHash(jwtService.sha256Hex(refreshToken))
                    .ifPresent(rt -> {
                        rt.setRevoked(true);
                        refreshTokenRepository.save(rt);
                    });
        }
    }

    @Transactional
    public Map<String, String> forgotPassword(ForgotPasswordRequest req) {
        String email = req.email().trim().toLowerCase();
        var userOpt = userRepository.findByEmailIgnoreCaseAndDeletedAtIsNull(email);
        if (userOpt.isPresent()) {
            UserAccount user = userOpt.get();
            String raw = jwtService.generateOpaqueToken();
            PasswordResetToken prt = new PasswordResetToken();
            prt.setUserId(user.getId());
            prt.setTokenHash(jwtService.sha256Hex(raw));
            prt.setExpiresAt(Instant.now().plus(1, ChronoUnit.HOURS));
            resetTokenRepository.save(prt);
            notificationService.sendEmail(email, "TaskOrbit Password Reset",
                    "Use this reset token within 1 hour: " + raw);
        }
        // Always return generic message to prevent email enumeration
        return Map.of("message", "If an account exists for that email, password reset instructions have been sent.");
    }

    @Transactional
    public void resetPassword(ResetPasswordRequest req) {
        PasswordResetToken prt = resetTokenRepository.findByTokenHash(jwtService.sha256Hex(req.token()))
                .orElseThrow(() -> ApiException.badRequest("Invalid or expired reset token."));
        if (prt.isUsed() || prt.getExpiresAt().isBefore(Instant.now())) {
            throw ApiException.badRequest("Reset token has expired or already been used.");
        }
        UserAccount user = userRepository.findById(prt.getUserId())
                .orElseThrow(() -> ApiException.notFound("Account not found."));
        user.setPasswordHash(passwordEncoder.encode(req.newPassword()));
        userRepository.save(user);
        prt.setUsed(true);
        resetTokenRepository.save(prt);
        // Revoke all active refresh tokens
        refreshTokenRepository.findByUserIdAndRevokedFalse(user.getId()).forEach(rt -> {
            rt.setRevoked(true);
            refreshTokenRepository.save(rt);
        });
        auditService.log(user.getCompanyId(), "PASSWORD_RESET", "USER", user.getId().toString(), "Password reset completed");
    }

    @Transactional
    public void verifyEmail(String rawToken) {
        EmailVerificationToken vt = verifyTokenRepository.findByTokenHash(jwtService.sha256Hex(rawToken))
                .orElseThrow(() -> ApiException.badRequest("Invalid verification token."));
        if (vt.isUsed() || vt.getExpiresAt().isBefore(Instant.now())) {
            throw ApiException.badRequest("Verification link has expired.");
        }
        UserAccount user = userRepository.findById(vt.getUserId())
                .orElseThrow(() -> ApiException.notFound("Account not found."));
        user.setEmailVerified(true);
        userRepository.save(user);
        vt.setUsed(true);
        verifyTokenRepository.save(vt);
    }

    public UserProfileDto me() {
        AuthPrincipal principal = TenantContext.currentUser();
        UserAccount user = userRepository.findById(principal.userId())
                .orElseThrow(() -> ApiException.notFound("User not found."));
        Company company = user.getCompanyId() != null ? companyRepository.findById(user.getCompanyId()).orElse(null) : null;
        return UserProfileDto.from(user, company);
    }

    @Transactional
    public UserProfileDto updateProfile(UpdateProfileRequest req) {
        UserAccount user = userRepository.findById(TenantContext.requireUserId())
                .orElseThrow(() -> ApiException.notFound("User not found."));
        user.setFullName(req.fullName().trim());
        user.setPhone(req.phone() != null ? req.phone().trim() : user.getPhone());
        user = userRepository.save(user);
        Company company = user.getCompanyId() != null ? companyRepository.findById(user.getCompanyId()).orElse(null) : null;
        return UserProfileDto.from(user, company);
    }

    @Transactional
    public void changePassword(ChangePasswordRequest req) {
        UserAccount user = userRepository.findById(TenantContext.requireUserId())
                .orElseThrow(() -> ApiException.notFound("User not found."));
        if (!passwordEncoder.matches(req.currentPassword(), user.getPasswordHash())) {
            throw ApiException.badRequest("Current password is incorrect.");
        }
        user.setPasswordHash(passwordEncoder.encode(req.newPassword()));
        userRepository.save(user);
        auditService.log(user.getCompanyId(), "PASSWORD_CHANGED", "USER", user.getId().toString(), "Password changed by user");
    }

    private AuthResponse issueTokens(UserAccount user, Company company, HttpServletRequest req) {
        Set<String> roles = user.getRoleNames();
        String access = jwtService.generateAccessToken(user.getId(), user.getCompanyId(), user.getEmail(), user.getFullName(), roles);
        String rawRefresh = jwtService.generateOpaqueToken();
        RefreshToken rt = new RefreshToken();
        rt.setUserId(user.getId());
        rt.setTokenHash(jwtService.sha256Hex(rawRefresh));
        rt.setExpiresAt(Instant.now().plusMillis(jwtService.getRefreshExpirationMs()));
        rt.setUserAgent(req != null ? req.getHeader("User-Agent") : null);
        rt.setIpAddress(req != null ? req.getRemoteAddr() : null);
        refreshTokenRepository.save(rt);
        return new AuthResponse(access, rawRefresh, jwtService.getAccessExpirationMs(), UserProfileDto.from(user, company));
    }

    private String buildPrefix(String name) {
        String letters = name.replaceAll("[^A-Za-z]", "").toUpperCase();
        if (letters.length() >= 3) return letters.substring(0, 3);
        return (letters + "INV").substring(0, 3);
    }

    public record RegisterCompanyRequest(
            @NotBlank @Size(max = 160) String companyName,
            @NotBlank @Size(max = 120) String ownerName,
            @NotBlank @Email String email,
            @NotBlank @Pattern(regexp = "^[0-9+\\-\\s]{10,15}$", message = "Enter a valid mobile number") String mobileNumber,
            @NotBlank @Size(min = 8, max = 100) String password,
            @NotBlank String businessCategory,
            String gstin,
            @NotBlank String businessAddress,
            @NotBlank @Pattern(regexp = "^[1-9][0-9]{5}$", message = "Enter a valid 6-digit Indian PIN code") String pinCode,
            @NotBlank String state,
            @NotBlank String city,
            String planCode
    ) {}

    public record RegisterCustomerRequest(
            @NotBlank String companySlug,
            @NotBlank String fullName,
            @NotBlank @Email String email,
            @NotBlank String phone,
            @NotBlank @Size(min = 8, max = 100) String password,
            @NotBlank String addressLine,
            @NotBlank String city,
            @NotBlank String state,
            @NotBlank @Pattern(regexp = "^[1-9][0-9]{5}$", message = "Enter a valid 6-digit Indian PIN code") String pinCode
    ) {}

    public record LoginRequest(@NotBlank @Email String email, @NotBlank String password) {}
    public record RefreshRequest(@NotBlank String refreshToken) {}
    public record ForgotPasswordRequest(@NotBlank @Email String email) {}
    public record ResetPasswordRequest(@NotBlank String token, @NotBlank @Size(min = 8, max = 100) String newPassword) {}
    public record UpdateProfileRequest(@NotBlank String fullName, String phone) {}
    public record ChangePasswordRequest(@NotBlank String currentPassword, @NotBlank @Size(min = 8, max = 100) String newPassword) {}

    public record CompanySummaryDto(
            UUID id, String name, String slug, String businessCategory,
            String city, String state, String status, boolean onboardingCompleted, String gstin
    ) {
        static CompanySummaryDto from(Company c) {
            return new CompanySummaryDto(c.getId(), c.getName(), c.getSlug(), c.getBusinessCategory(),
                    c.getCity(), c.getState(), c.getStatus(), c.isOnboardingCompleted(), c.getGstin());
        }
    }

    public record UserProfileDto(
            UUID id, UUID companyId, String fullName, String email, String phone,
            String status, boolean emailVerified, List<String> roles, CompanySummaryDto company
    ) {
        static UserProfileDto from(UserAccount u, Company c) {
            return new UserProfileDto(u.getId(), u.getCompanyId(), u.getFullName(), u.getEmail(), u.getPhone(),
                    u.getStatus(), u.isEmailVerified(), u.getRoleNames().stream().sorted().toList(),
                    c != null ? CompanySummaryDto.from(c) : null);
        }
    }

    public record AuthResponse(String accessToken, String refreshToken, long expiresInMs, UserProfileDto user) {}

    @RestController
    @RequestMapping("/api/auth")
    @Tag(name = "Authentication")
    public static class AuthController {
        private final AuthService authService;

        public AuthController(AuthService authService) {
            this.authService = authService;
        }

        @PostMapping("/register-company")
        public ApiResponse<AuthResponse> registerCompany(@Valid @RequestBody RegisterCompanyRequest req, HttpServletRequest httpReq) {
            return ApiResponse.ok("Company workspace created successfully.", authService.registerCompany(req, httpReq));
        }

        @PostMapping("/register-customer")
        public ApiResponse<AuthResponse> registerCustomer(@Valid @RequestBody RegisterCustomerRequest req, HttpServletRequest httpReq) {
            return ApiResponse.ok("Customer account created successfully.", authService.registerCustomer(req, httpReq));
        }

        @PostMapping("/login")
        public ApiResponse<AuthResponse> login(@Valid @RequestBody LoginRequest req, HttpServletRequest httpReq) {
            return ApiResponse.ok("Login successful.", authService.login(req, httpReq));
        }

        @PostMapping("/refresh")
        public ApiResponse<AuthResponse> refresh(@Valid @RequestBody RefreshRequest req, HttpServletRequest httpReq) {
            return ApiResponse.ok(authService.refresh(req, httpReq));
        }

        @PostMapping("/logout")
        public ApiResponse<Void> logout(@RequestBody(required = false) RefreshRequest req) {
            authService.logout(req != null ? req.refreshToken() : null);
            return ApiResponse.message("Logged out successfully.");
        }

        @PostMapping("/forgot-password")
        public ApiResponse<Map<String, String>> forgot(@Valid @RequestBody ForgotPasswordRequest req) {
            return ApiResponse.ok(authService.forgotPassword(req));
        }

        @PostMapping("/reset-password")
        public ApiResponse<Void> reset(@Valid @RequestBody ResetPasswordRequest req) {
            authService.resetPassword(req);
            return ApiResponse.message("Password has been reset successfully.");
        }

        @GetMapping("/verify-email")
        public ApiResponse<Void> verifyEmail(@RequestParam String token) {
            authService.verifyEmail(token);
            return ApiResponse.message("Email verified successfully.");
        }

        @GetMapping("/me")
        public ApiResponse<UserProfileDto> me() {
            return ApiResponse.ok(authService.me());
        }

        @PutMapping("/profile")
        public ApiResponse<UserProfileDto> updateProfile(@Valid @RequestBody UpdateProfileRequest req) {
            return ApiResponse.ok("Profile updated.", authService.updateProfile(req));
        }

        @PostMapping("/change-password")
        public ApiResponse<Void> changePassword(@Valid @RequestBody ChangePasswordRequest req) {
            authService.changePassword(req);
            return ApiResponse.message("Password changed successfully.");
        }
    }
}
