import React, { useState } from 'react';
import { Link, NavLink, Outlet, useNavigate } from 'react-router-dom';
import { useQuery } from '@tanstack/react-query';
import {
  LayoutDashboard, CalendarCheck, Briefcase, CalendarDays, Radio, Users,
  Wrench, Grid3X3, Package, FileText, CreditCard, BarChart3, Bell, Star,
  UserCog, Layers, Settings, LifeBuoy, LogOut, Menu, X, ShieldCheck, User,
  Orbit,
} from 'lucide-react';
import { useAuth } from '../../context/AuthContext';
import { api, unwrap } from '../../api/client';

interface NavItem {
  label: string;
  to: string;
  icon: React.ComponentType<{ className?: string }>;
  roles?: string[];
}

const COMPANY_NAV: NavItem[] = [
  { label: 'Dashboard', to: '/dashboard', icon: LayoutDashboard },
  { label: 'Bookings', to: '/bookings', icon: CalendarCheck },
  { label: 'Jobs', to: '/jobs', icon: Briefcase },
  { label: 'Schedule & Calendar', to: '/schedule', icon: CalendarDays },
  { label: 'Dispatch Center', to: '/dispatch', icon: Radio },
  { label: 'Customers', to: '/customers', icon: Users },
  { label: 'Technicians', to: '/technicians', icon: Wrench },
  { label: 'Services', to: '/services', icon: Grid3X3 },
  { label: 'Inventory', to: '/inventory', icon: Package },
  { label: 'Invoices', to: '/invoices', icon: FileText },
  { label: 'Payments', to: '/payments', icon: CreditCard },
  { label: 'Reports & Analytics', to: '/reports', icon: BarChart3, roles: ['COMPANY_OWNER', 'ADMIN'] },
  { label: 'Notifications', to: '/notifications', icon: Bell },
  { label: 'Reviews', to: '/reviews', icon: Star },
  { label: 'Team Management', to: '/team', icon: UserCog, roles: ['COMPANY_OWNER', 'ADMIN'] },
  { label: 'Subscription', to: '/subscription', icon: Layers, roles: ['COMPANY_OWNER', 'ADMIN'] },
  { label: 'Settings', to: '/settings', icon: Settings, roles: ['COMPANY_OWNER', 'ADMIN'] },
  { label: 'Help & Support', to: '/support', icon: LifeBuoy },
];

const PLATFORM_NAV: NavItem[] = [
  { label: 'Overview', to: '/platform', icon: LayoutDashboard },
  { label: 'Companies', to: '/platform/companies', icon: ShieldCheck },
  { label: 'Subscription Plans', to: '/platform/plans', icon: Layers },
  { label: 'Support Tickets', to: '/platform/support', icon: LifeBuoy },
  { label: 'Platform Settings', to: '/platform/settings', icon: Settings },
];

export const AppShell: React.FC<{ mode?: 'company' | 'platform' }> = ({ mode = 'company' }) => {
  const { user, logout, hasRole } = useAuth();
  const navigate = useNavigate();
  const [drawerOpen, setDrawerOpen] = useState(false);

  const navItems = (mode === 'platform' ? PLATFORM_NAV : COMPANY_NAV).filter(
    (item) => !item.roles || item.roles.some((r) => hasRole(r))
  );

  const { data: unreadData } = useQuery({
    queryKey: ['unread-count'],
    queryFn: () => unwrap<{ count: number }>(api.get('/notifications/unread-count')),
    refetchInterval: 30000,
    enabled: Boolean(user),
  });
  const unread = unreadData?.count ?? 0;

  const handleLogout = async () => {
    await logout();
    navigate('/login');
  };

  const sidebarContent = (
    <div className="flex flex-col h-full">
      <div className="flex items-center justify-between h-14 px-4 border-b border-slate-200/80 shrink-0">
        <Link to={mode === 'platform' ? '/platform' : '/dashboard'} className="flex items-center gap-2">
          <div className="w-8 h-8 rounded-lg bg-brand-600 text-white flex items-center justify-center shadow-sm">
            <Orbit className="w-4 h-4" />
          </div>
          <div className="leading-tight">
            <div className="text-sm font-bold text-slate-900 tracking-tight">TaskOrbit</div>
            <div className="text-[10px] text-slate-500 font-medium truncate max-w-[140px]">
              {mode === 'platform' ? 'Platform Admin' : user?.company?.name ?? 'Workspace'}
            </div>
          </div>
        </Link>
        <button className="lg:hidden text-slate-500 p-1" onClick={() => setDrawerOpen(false)} aria-label="Close sidebar">
          <X className="w-5 h-5" />
        </button>
      </div>

      <nav className="flex-1 overflow-y-auto px-2.5 py-3 space-y-0.5">
        {navItems.map((item) => {
          const Icon = item.icon;
          return (
            <NavLink
              key={item.to}
              to={item.to}
              end={item.to === '/platform' || item.to === '/dashboard'}
              onClick={() => setDrawerOpen(false)}
              className={({ isActive }) =>
                `flex items-center gap-2.5 px-3 py-2 rounded-lg text-[13px] font-medium transition-colors ${
                  isActive
                    ? 'bg-brand-50 text-brand-700'
                    : 'text-slate-600 hover:bg-slate-100 hover:text-slate-900'
                }`
              }
            >
              <Icon className="w-4 h-4 shrink-0" />
              <span className="truncate">{item.label}</span>
              {item.to === '/notifications' && unread > 0 && (
                <span className="ml-auto inline-flex items-center justify-center min-w-[18px] h-[18px] px-1 rounded-full bg-brand-600 text-white text-[10px] font-semibold">
                  {unread}
                </span>
              )}
            </NavLink>
          );
        })}
      </nav>

      <div className="p-3 border-t border-slate-200/80 shrink-0">
        <div className="flex items-center gap-2.5 px-2 py-1.5">
          <div className="w-8 h-8 rounded-full bg-slate-200 text-slate-700 flex items-center justify-center text-xs font-semibold shrink-0">
            {user?.fullName?.slice(0, 2).toUpperCase() || 'U'}
          </div>
          <div className="min-w-0 flex-1">
            <div className="text-xs font-semibold text-slate-900 truncate">{user?.fullName}</div>
            <div className="text-[11px] text-slate-500 truncate">{user?.roles?.[0]?.replace('_', ' ')}</div>
          </div>
        </div>
        <div className="flex gap-1 mt-1.5">
          <Link
            to="/profile"
            className="flex-1 inline-flex items-center justify-center gap-1.5 px-2 py-1.5 text-xs font-medium text-slate-600 rounded-md hover:bg-slate-100"
          >
            <User className="w-3.5 h-3.5" />
            Profile
          </Link>
          <button
            onClick={handleLogout}
            className="flex-1 inline-flex items-center justify-center gap-1.5 px-2 py-1.5 text-xs font-medium text-red-600 rounded-md hover:bg-red-50"
          >
            <LogOut className="w-3.5 h-3.5" />
            Sign out
          </button>
        </div>
      </div>
    </div>
  );

  return (
    <div className="min-h-screen flex bg-slate-50">
      {/* Desktop sidebar */}
      <aside className="hidden lg:block w-60 bg-white border-r border-slate-200/80 fixed inset-y-0 left-0 z-30">
        {sidebarContent}
      </aside>

      {/* Mobile drawer */}
      {drawerOpen && (
        <div className="fixed inset-0 z-50 lg:hidden flex">
          <div className="w-64 bg-white border-r border-slate-200 shadow-xl h-full">{sidebarContent}</div>
          <div className="flex-1 bg-slate-900/40" onClick={() => setDrawerOpen(false)} />
        </div>
      )}

      <div className="flex-1 lg:pl-60 flex flex-col min-w-0">
        <header className="h-14 bg-white border-b border-slate-200/80 sticky top-0 z-20 flex items-center justify-between px-4 lg:px-6">
          <div className="flex items-center gap-3 min-w-0">
            <button
              className="lg:hidden p-1.5 text-slate-600 rounded-lg hover:bg-slate-100"
              onClick={() => setDrawerOpen(true)}
              aria-label="Open menu"
            >
              <Menu className="w-5 h-5" />
            </button>
            <div className="hidden sm:flex items-center gap-2 text-xs text-slate-500">
              <span className="inline-flex items-center gap-1.5 rounded-full bg-slate-100 px-2.5 py-1 font-medium text-slate-700">
                Asia/Kolkata (IST)
              </span>
              {user?.company && mode === 'company' && (
                <span className="truncate">
                  {user.company.city}, {user.company.state}
                </span>
              )}
            </div>
          </div>

          <div className="flex items-center gap-2">
            {mode === 'company' && (
              <Link
                to="/bookings"
                className="hidden sm:inline-flex items-center text-xs font-medium text-brand-700 bg-brand-50 hover:bg-brand-100 px-2.5 py-1.5 rounded-lg"
              >
                + New Booking
              </Link>
            )}
            <Link
              to="/notifications"
              className="relative p-2 text-slate-600 hover:bg-slate-100 rounded-lg"
              aria-label="Notifications"
            >
              <Bell className="w-4 h-4" />
              {unread > 0 && (
                <span className="absolute top-1.5 right-1.5 w-2 h-2 rounded-full bg-red-500" />
              )}
            </Link>
          </div>
        </header>

        <main className="flex-1 p-4 lg:p-6 max-w-[1440px] w-full mx-auto">
          <Outlet />
        </main>
      </div>
    </div>
  );
};
