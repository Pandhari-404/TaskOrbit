import React from 'react';
import { Link } from 'react-router-dom';
import { useQuery } from '@tanstack/react-query';
import {
  ResponsiveContainer, AreaChart, Area, XAxis, YAxis, Tooltip, CartesianGrid,
  BarChart, Bar, PieChart, Pie, Cell,
} from 'recharts';
import {
  Users, Wrench, CalendarCheck, Briefcase, Clock, CheckCircle2,
  XCircle, IndianRupee, AlertCircle, Package, ArrowUpRight,
} from 'lucide-react';
import { api, unwrap } from '../../api/client';
import { DashboardOverview } from '../../types';
import { formatDateIST, formatDateTimeIST, formatINR } from '../../lib/format';
import { Card, LoadingState, PageHeader, StatCard, StatusBadge, Button } from '../../components/ui';

const PIE_COLORS = ['#2563eb', '#10b981', '#f59e0b', '#6366f1', '#ec4899', '#0ea5e9'];

export const DashboardPage: React.FC = () => {
  const { data, isLoading, error } = useQuery({
    queryKey: ['dashboard-overview'],
    queryFn: () => unwrap<DashboardOverview>(api.get('/dashboard/overview')),
  });

  if (isLoading) return <LoadingState label="Loading live dashboard metrics..." />;
  if (error || !data) {
    return (
      <Card className="p-8 text-center text-sm text-red-600">
        Unable to load dashboard analytics. Please ensure the backend API is reachable.
      </Card>
    );
  }

  return (
    <div className="space-y-6">
      <PageHeader
        title="Operations Dashboard"
        subtitle="Live metrics from your workspace database (Asia/Kolkata IST)"
        actions={
          <>
            <Link to="/bookings"><Button variant="secondary" size="sm">New Booking</Button></Link>
            <Link to="/dispatch"><Button size="sm">Open Dispatch Center</Button></Link>
          </>
        }
      />

      {/* Top KPI Grid */}
      <div className="grid grid-cols-2 md:grid-cols-3 lg:grid-cols-5 gap-3.5">
        <StatCard label="Total Revenue" value={formatINR(data.totalRevenueInr)} icon={<IndianRupee className="w-4 h-4" />} accent="emerald" />
        <StatCard label="Pending Payments" value={formatINR(data.pendingPaymentsInr)} icon={<AlertCircle className="w-4 h-4" />} accent="amber" />
        <StatCard label="Total Customers" value={data.totalCustomers} icon={<Users className="w-4 h-4" />} accent="blue" />
        <StatCard label="Technicians" value={data.totalTechnicians} icon={<Wrench className="w-4 h-4" />} accent="slate" />
        <StatCard label="Total Bookings" value={data.totalBookings} icon={<CalendarCheck className="w-4 h-4" />} accent="blue" />
        <StatCard label="Today's Jobs" value={data.todaysJobs} icon={<Briefcase className="w-4 h-4" />} accent="blue" />
        <StatCard label="Pending Jobs" value={data.pendingJobs} icon={<Clock className="w-4 h-4" />} accent="amber" />
        <StatCard label="In Progress" value={data.inProgressJobs} icon={<Briefcase className="w-4 h-4" />} accent="blue" />
        <StatCard label="Completed Jobs" value={data.completedJobs} icon={<CheckCircle2 className="w-4 h-4" />} accent="emerald" />
        <StatCard label="Cancelled Jobs" value={data.cancelledJobs} icon={<XCircle className="w-4 h-4" />} accent="red" />
      </div>

      {data.lowStockCount > 0 && (
        <div className="flex items-center justify-between gap-3 rounded-xl border border-amber-200 bg-amber-50 px-4 py-3 text-xs text-amber-800">
          <div className="flex items-center gap-2 font-medium">
            <Package className="w-4 h-4" />
            <span>{data.lowStockCount} inventory item{data.lowStockCount > 1 ? 's are' : ' is'} below minimum stock level.</span>
          </div>
          <Link to="/inventory" className="font-semibold underline shrink-0">View Inventory →</Link>
        </div>
      )}

      {/* Charts Row 1 */}
      <div className="grid lg:grid-cols-3 gap-4">
        <Card className="p-5 lg:col-span-2">
          <div className="flex items-center justify-between mb-4">
            <div>
              <h2 className="text-sm font-semibold text-slate-900">Revenue Overview (Last 6 Months)</h2>
              <p className="text-xs text-slate-500">Collected payments in INR</p>
            </div>
          </div>
          <div className="h-64">
            <ResponsiveContainer width="100%" height="100%">
              <AreaChart data={data.monthlySeries}>
                <defs>
                  <linearGradient id="revGrad" x1="0" y1="0" x2="0" y2="1">
                    <stop offset="5%" stopColor="#2563eb" stopOpacity={0.18} />
                    <stop offset="95%" stopColor="#2563eb" stopOpacity={0} />
                  </linearGradient>
                </defs>
                <CartesianGrid strokeDasharray="3 3" stroke="#e2e8f0" vertical={false} />
                <XAxis dataKey="month" tick={{ fontSize: 11, fill: '#64748b' }} axisLine={false} tickLine={false} />
                <YAxis tick={{ fontSize: 11, fill: '#64748b' }} axisLine={false} tickLine={false} tickFormatter={(v) => `₹${v}`} />
                <Tooltip formatter={(v: number) => [formatINR(v), 'Revenue']} />
                <Area type="monotone" dataKey="revenue" stroke="#2563eb" strokeWidth={2} fill="url(#revGrad)" />
              </AreaChart>
            </ResponsiveContainer>
          </div>
        </Card>

        <Card className="p-5">
          <h2 className="text-sm font-semibold text-slate-900">Payment Status Overview</h2>
          <p className="text-xs text-slate-500 mb-3">Invoice collections breakdown</p>
          <div className="h-52">
            <ResponsiveContainer width="100%" height="100%">
              <PieChart>
                <Pie data={data.paymentBreakdown} dataKey="value" nameKey="name" innerRadius={48} outerRadius={78} paddingAngle={3}>
                  {data.paymentBreakdown.map((_, idx) => (
                    <Cell key={idx} fill={['#10b981', '#f59e0b', '#ef4444'][idx % 3]} />
                  ))}
                </Pie>
                <Tooltip formatter={(v: number) => formatINR(v)} />
              </PieChart>
            </ResponsiveContainer>
          </div>
          <div className="grid grid-cols-3 gap-2 text-center text-xs mt-1">
            {data.paymentBreakdown.map((p, idx) => (
              <div key={p.name}>
                <div className="flex items-center justify-center gap-1 text-slate-500">
                  <span className="w-2 h-2 rounded-full" style={{ backgroundColor: ['#10b981', '#f59e0b', '#ef4444'][idx] }} />
                  {p.name}
                </div>
                <div className="font-semibold text-slate-900 tabular-nums mt-0.5">{formatINR(p.value)}</div>
              </div>
            ))}
          </div>
        </Card>
      </div>

      {/* Charts Row 2 */}
      <div className="grid lg:grid-cols-3 gap-4">
        <Card className="p-5">
          <h2 className="text-sm font-semibold text-slate-900">Monthly Bookings & Completions</h2>
          <p className="text-xs text-slate-500 mb-3">Operational throughput</p>
          <div className="h-56">
            <ResponsiveContainer width="100%" height="100%">
              <BarChart data={data.monthlySeries}>
                <CartesianGrid strokeDasharray="3 3" stroke="#e2e8f0" vertical={false} />
                <XAxis dataKey="month" tick={{ fontSize: 11, fill: '#64748b' }} axisLine={false} tickLine={false} />
                <YAxis allowDecimals={false} tick={{ fontSize: 11, fill: '#64748b' }} axisLine={false} tickLine={false} />
                <Tooltip />
                <Bar dataKey="bookings" name="Bookings" fill="#2563eb" radius={[4, 4, 0, 0]} />
                <Bar dataKey="completedJobs" name="Completed" fill="#10b981" radius={[4, 4, 0, 0]} />
              </BarChart>
            </ResponsiveContainer>
          </div>
        </Card>

        <Card className="p-5">
          <h2 className="text-sm font-semibold text-slate-900">Technician Performance</h2>
          <p className="text-xs text-slate-500 mb-3">Assigned vs completed jobs</p>
          <div className="h-56">
            <ResponsiveContainer width="100%" height="100%">
              <BarChart data={data.technicianPerformance} layout="vertical" margin={{ left: 10 }}>
                <XAxis type="number" allowDecimals={false} tick={{ fontSize: 11, fill: '#64748b' }} />
                <YAxis type="category" dataKey="name" width={85} tick={{ fontSize: 11, fill: '#334155' }} />
                <Tooltip />
                <Bar dataKey="assigned" name="Assigned" fill="#cbd5e1" radius={[0, 4, 4, 0]} />
                <Bar dataKey="completed" name="Completed" fill="#2563eb" radius={[0, 4, 4, 0]} />
              </BarChart>
            </ResponsiveContainer>
          </div>
        </Card>

        <Card className="p-5">
          <h2 className="text-sm font-semibold text-slate-900">Service Category Split</h2>
          <p className="text-xs text-slate-500 mb-3">Jobs by category</p>
          {data.categorySeries.length === 0 ? (
            <p className="text-xs text-slate-400 py-16 text-center">No jobs yet.</p>
          ) : (
            <div className="h-56">
              <ResponsiveContainer width="100%" height="100%">
                <PieChart>
                  <Pie data={data.categorySeries} dataKey="value" nameKey="name" outerRadius={78}>
                    {data.categorySeries.map((_, i) => <Cell key={i} fill={PIE_COLORS[i % PIE_COLORS.length]} />)}
                  </Pie>
                  <Tooltip />
                </PieChart>
              </ResponsiveContainer>
            </div>
          )}
        </Card>
      </div>

      {/* Tables & Feeds */}
      <div className="grid lg:grid-cols-3 gap-4">
        <Card className="lg:col-span-2 overflow-hidden">
          <div className="flex items-center justify-between px-5 py-3.5 border-b border-slate-100">
            <h2 className="text-sm font-semibold text-slate-900">Recent Bookings</h2>
            <Link to="/bookings" className="text-xs font-medium text-brand-600 inline-flex items-center gap-0.5 hover:underline">
              View all <ArrowUpRight className="w-3.5 h-3.5" />
            </Link>
          </div>
          <div className="overflow-x-auto">
            <table className="w-full text-xs">
              <thead className="bg-slate-50 text-slate-500 text-left">
                <tr>
                  <th className="px-4 py-2.5 font-medium">Ref</th>
                  <th className="px-4 py-2.5 font-medium">Customer</th>
                  <th className="px-4 py-2.5 font-medium">Service</th>
                  <th className="px-4 py-2.5 font-medium">Scheduled</th>
                  <th className="px-4 py-2.5 font-medium">Amount</th>
                  <th className="px-4 py-2.5 font-medium">Status</th>
                </tr>
              </thead>
              <tbody className="divide-y divide-slate-100">
                {data.recentBookings.length === 0 ? (
                  <tr><td colSpan={6} className="px-4 py-8 text-center text-slate-400">No bookings recorded yet.</td></tr>
                ) : (
                  data.recentBookings.map((b) => (
                    <tr key={b.id} className="hover:bg-slate-50">
                      <td className="px-4 py-2.5 font-medium text-slate-900">{b.bookingRef}</td>
                      <td className="px-4 py-2.5 text-slate-700">{b.customerName}</td>
                      <td className="px-4 py-2.5 text-slate-600">{b.serviceName}</td>
                      <td className="px-4 py-2.5 text-slate-500 whitespace-nowrap">{formatDateIST(b.scheduledDate)}</td>
                      <td className="px-4 py-2.5 font-medium text-slate-900 tabular-nums">{formatINR(b.amount)}</td>
                      <td className="px-4 py-2.5"><StatusBadge status={b.status} /></td>
                    </tr>
                  ))
                )}
              </tbody>
            </table>
          </div>
        </Card>

        <Card className="p-5">
          <h2 className="text-sm font-semibold text-slate-900 mb-3">Recent Activity</h2>
          <div className="space-y-3">
            {data.recentActivities.length === 0 ? (
              <p className="text-xs text-slate-400 py-8 text-center">No recent job activity.</p>
            ) : (
              data.recentActivities.map((a) => (
                <div key={a.id} className="flex gap-2.5 text-xs">
                  <div className="w-2 h-2 rounded-full bg-brand-600 mt-1.5 shrink-0" />
                  <div className="min-w-0">
                    <p className="text-slate-800">
                      <span className="font-medium">{a.actor || 'System'}</span> → <StatusBadge status={a.status} />
                    </p>
                    {a.note && <p className="text-slate-500 mt-0.5 truncate">{a.note}</p>}
                    <p className="text-[11px] text-slate-400 mt-0.5">{formatDateTimeIST(a.createdAt)}</p>
                  </div>
                </div>
              ))
            )}
          </div>
        </Card>
      </div>
    </div>
  );
};
