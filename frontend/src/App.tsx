import React from 'react';
import { BrowserRouter, Navigate, Route, Routes } from 'react-router-dom';
import { AuthProvider, useAuth } from './context/AuthContext';
import { ToastProvider } from './context/ToastContext';
import { OfflineQueueProvider } from './context/OfflineQueueContext';
import { AppShell } from './components/layout/AppShell';
import { LoadingState } from './components/ui';
import { LandingPage } from './pages/public/LandingPage';
import { LoginPage } from './pages/public/LoginPage';
import { RegisterCompanyPage } from './pages/public/RegisterCompanyPage';
import { ForgotPasswordPage, ResetPasswordPage, VerifyEmailPage } from './pages/public/ForgotResetPages';
import { OnboardingPage } from './pages/onboarding/OnboardingPage';
import { DashboardPage } from './pages/dashboard/DashboardPage';
import { CustomersPage } from './pages/customers/CustomersPage';
import { TechniciansPage } from './pages/technicians/TechniciansPage';
import { ServicesPage } from './pages/services/ServicesPage';
import { BookingsPage } from './pages/bookings/BookingsPage';
import { JobsPage } from './pages/jobs/JobsPage';
import { DispatchPage } from './pages/dispatch/DispatchPage';
import { SchedulePage } from './pages/schedule/SchedulePage';
import { InventoryPage } from './pages/inventory/InventoryPage';
import { InvoicesPage } from './pages/invoices/InvoicesPage';
import { PaymentsPage } from './pages/payments/PaymentsPage';
import { ReportsPage } from './pages/reports/ReportsPage';
import { NotificationsPage, ReviewsPage } from './pages/engagement/NotificationsAndReviews';
import { TeamPage, SubscriptionPage } from './pages/workspace/TeamAndSubscription';
import { SettingsPage, SupportPage, ProfilePage } from './pages/workspace/SettingsSupportProfile';
import { TechDashboardPage } from './pages/technician/TechDashboardPage';
import { CustomerPortalPage } from './pages/customer/CustomerPortalPage';
import {
  PlatformCompaniesPage, PlatformDashboardPage, PlatformPlansPage, PlatformSettingsPage,
} from './pages/platform/PlatformAdminPages';

const RequireAuth: React.FC<{ children: React.ReactNode; roles?: string[] }> = ({ children, roles }) => {
  const { user, loading, isAuthenticated, homeRoute } = useAuth();
  if (loading) return <div className="min-h-screen flex items-center justify-center"><LoadingState /></div>;
  if (!isAuthenticated || !user) return <Navigate to="/login" replace />;
  if (roles && !roles.some((r) => user.roles.includes(r))) {
    return <Navigate to={homeRoute()} replace />;
  }
  return <>{children}</>;
};

export const App: React.FC = () => {
  return (
    <ToastProvider>
      <AuthProvider>
        <OfflineQueueProvider>
          <BrowserRouter>
            <Routes>
              {/* Public routes */}
              <Route path="/" element={<LandingPage />} />
              <Route path="/login" element={<LoginPage />} />
              <Route path="/register" element={<RegisterCompanyPage />} />
              <Route path="/forgot-password" element={<ForgotPasswordPage />} />
              <Route path="/reset-password" element={<ResetPasswordPage />} />
              <Route path="/verify-email" element={<VerifyEmailPage />} />

              {/* Onboarding */}
              <Route path="/onboarding" element={<RequireAuth roles={['COMPANY_OWNER', 'ADMIN']}><OnboardingPage /></RequireAuth>} />

              {/* Technician Mobile PWA */}
              <Route path="/tech" element={<RequireAuth roles={['TECHNICIAN', 'COMPANY_OWNER', 'ADMIN']}><TechDashboardPage /></RequireAuth>} />

              {/* Customer Portal */}
              <Route path="/portal" element={<RequireAuth roles={['CUSTOMER', 'COMPANY_OWNER', 'ADMIN']}><CustomerPortalPage /></RequireAuth>} />

              {/* Platform Super Admin */}
              <Route path="/platform" element={<RequireAuth roles={['SUPER_ADMIN']}><AppShell mode="platform" /></RequireAuth>}>
                <Route index element={<PlatformDashboardPage />} />
                <Route path="companies" element={<PlatformCompaniesPage />} />
                <Route path="plans" element={<PlatformPlansPage />} />
                <Route path="support" element={<SupportPage />} />
                <Route path="settings" element={<PlatformSettingsPage />} />
              </Route>

              {/* Company Workspace */}
              <Route element={<RequireAuth roles={['COMPANY_OWNER', 'ADMIN', 'DISPATCHER']}><AppShell mode="company" /></RequireAuth>}>
                <Route path="/dashboard" element={<DashboardPage />} />
                <Route path="/bookings" element={<BookingsPage />} />
                <Route path="/jobs" element={<JobsPage />} />
                <Route path="/schedule" element={<SchedulePage />} />
                <Route path="/dispatch" element={<DispatchPage />} />
                <Route path="/customers" element={<CustomersPage />} />
                <Route path="/technicians" element={<TechniciansPage />} />
                <Route path="/services" element={<ServicesPage />} />
                <Route path="/inventory" element={<InventoryPage />} />
                <Route path="/invoices" element={<InvoicesPage />} />
                <Route path="/payments" element={<PaymentsPage />} />
                <Route path="/reports" element={<ReportsPage />} />
                <Route path="/notifications" element={<NotificationsPage />} />
                <Route path="/reviews" element={<ReviewsPage />} />
                <Route path="/team" element={<TeamPage />} />
                <Route path="/subscription" element={<SubscriptionPage />} />
                <Route path="/settings" element={<SettingsPage />} />
                <Route path="/support" element={<SupportPage />} />
                <Route path="/profile" element={<ProfilePage />} />
              </Route>

              <Route path="*" element={<Navigate to="/" replace />} />
            </Routes>
          </BrowserRouter>
        </OfflineQueueProvider>
      </AuthProvider>
    </ToastProvider>
  );
};

export default App;
