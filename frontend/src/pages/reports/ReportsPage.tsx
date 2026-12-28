import React, { useState } from 'react';
import { useQuery } from '@tanstack/react-query';
import { ResponsiveContainer, BarChart, Bar, XAxis, YAxis, Tooltip, CartesianGrid } from 'recharts';
import { Download, FileSpreadsheet } from 'lucide-react';
import { api, getApiError, unwrap } from '../../api/client';
import { useToast } from '../../context/ToastContext';
import { formatINR, todayISO } from '../../lib/format';
import { Button, Card, inputClass, LoadingState, PageHeader, StatCard } from '../../components/ui';

interface ReportSummary {
  from: string;
  to: string;
  totalRevenueCollected: number;
  pendingInvoicesAmount: number;
  totalBookings: number;
  totalJobs: number;
  completedJobs: number;
  cancelledJobs: number;
  completionRate: number;
  cancellationRate: number;
  newCustomers: number;
  inventoryUsageMovements: number;
  serviceRevenue: { serviceName: string; jobCount: number; revenue: number }[];
  technicianPerformance: { technicianName: string; assignedJobs: number; completedJobs: number; revenue: number; rating: number }[];
}

export const ReportsPage: React.FC = () => {
  const toast = useToast();
  const d30 = new Date(Date.now() - 30 * 86400000);
  const [from, setFrom] = useState(new Intl.DateTimeFormat('en-CA', { timeZone: 'Asia/Kolkata' }).format(d30));
  const [to, setTo] = useState(todayISO());

  const { data, isLoading } = useQuery({
    queryKey: ['reports-summary', from, to],
    queryFn: () => unwrap<ReportSummary>(api.get('/reports/summary', { params: { from, to } })),
  });

  const exportFile = async (type: 'csv' | 'pdf') => {
    try {
      const res = await api.get(`/reports/export/${type}`, { params: { from, to }, responseType: 'blob' });
      const url = URL.createObjectURL(new Blob([res.data]));
      const a = document.createElement('a');
      a.href = url;
      a.download = `taskorbit-report-${from}-to-${to}.${type}`;
      a.click();
      URL.revokeObjectURL(url);
    } catch (err) {
      toast.error(getApiError(err));
    }
  };

  return (
    <div className="space-y-5">
      <PageHeader
        title="Reports & Analytics"
        subtitle="Revenue, completion rates, technician performance, and service-wise reports"
        actions={
          <>
            <Button variant="secondary" size="sm" onClick={() => exportFile('csv')}><FileSpreadsheet className="w-4 h-4" /> Export CSV</Button>
            <Button variant="secondary" size="sm" onClick={() => exportFile('pdf')}><Download className="w-4 h-4" /> Export PDF</Button>
          </>
        }
      />

      <Card className="p-3.5 flex flex-wrap items-center gap-3 text-xs">
        <span className="font-medium text-slate-600">Date Range (IST):</span>
        <input type="date" value={from} onChange={(e) => setFrom(e.target.value)} className={`${inputClass} w-auto`} />
        <span className="text-slate-400">to</span>
        <input type="date" value={to} onChange={(e) => setTo(e.target.value)} className={`${inputClass} w-auto`} />
      </Card>

      {isLoading || !data ? <LoadingState /> : (
        <>
          <div className="grid grid-cols-2 lg:grid-cols-5 gap-3.5">
            <StatCard label="Revenue Collected" value={formatINR(data.totalRevenueCollected)} accent="emerald" />
            <StatCard label="Pending Invoices" value={formatINR(data.pendingInvoicesAmount)} accent="amber" />
            <StatCard label="Completion Rate" value={`${data.completionRate}%`} accent="blue" />
            <StatCard label="Cancellation Rate" value={`${data.cancellationRate}%`} accent="red" />
            <StatCard label="New Customers" value={data.newCustomers} accent="slate" />
          </div>

          <div className="grid lg:grid-cols-2 gap-4">
            <Card className="p-5">
              <h2 className="text-sm font-semibold text-slate-900 mb-3">Service-wise Revenue (INR)</h2>
              <div className="h-64">
                <ResponsiveContainer width="100%" height="100%">
                  <BarChart data={data.serviceRevenue}>
                    <CartesianGrid strokeDasharray="3 3" stroke="#e2e8f0" vertical={false} />
                    <XAxis dataKey="serviceName" tick={{ fontSize: 10, fill: '#64748b' }} />
                    <YAxis tick={{ fontSize: 11, fill: '#64748b' }} />
                    <Tooltip formatter={(v: number) => formatINR(v)} />
                    <Bar dataKey="revenue" fill="#2563eb" radius={[4, 4, 0, 0]} />
                  </BarChart>
                </ResponsiveContainer>
              </div>
            </Card>

            <Card className="p-5">
              <h2 className="text-sm font-semibold text-slate-900 mb-3">Technician Performance</h2>
              <div className="overflow-x-auto">
                <table className="w-full text-xs">
                  <thead className="bg-slate-50 text-slate-500 text-left">
                    <tr><th className="px-3 py-2">Technician</th><th className="px-3 py-2">Assigned</th><th className="px-3 py-2">Completed</th><th className="px-3 py-2">Revenue</th><th className="px-3 py-2">Rating</th></tr>
                  </thead>
                  <tbody className="divide-y">
                    {data.technicianPerformance.length === 0 ? (
                      <tr><td colSpan={5} className="px-3 py-6 text-center text-slate-400">No technician job data in selected range.</td></tr>
                    ) : data.technicianPerformance.map((t) => (
                      <tr key={t.technicianName}>
                        <td className="px-3 py-2 font-medium">{t.technicianName}</td>
                        <td className="px-3 py-2">{t.assignedJobs}</td>
                        <td className="px-3 py-2">{t.completedJobs}</td>
                        <td className="px-3 py-2 tabular-nums">{formatINR(t.revenue)}</td>
                        <td className="px-3 py-2">{Number(t.rating || 0).toFixed(1)}</td>
                      </tr>
                    ))}
                  </tbody>
                </table>
              </div>
            </Card>
          </div>
        </>
      )}
    </div>
  );
};
