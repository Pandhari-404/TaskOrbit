import React, { useState } from 'react';
import { useMutation, useQuery, useQueryClient } from '@tanstack/react-query';
import { api, getApiError, unwrap } from '../../api/client';
import { PageResponse, PlanDto } from '../../types';
import { useToast } from '../../context/ToastContext';
import { formatDateIST, formatINR } from '../../lib/format';
import { Button, Card, Field, inputClass, LoadingState, PageHeader, StatCard, StatusBadge } from '../../components/ui';

interface PlatformAnalytics {
  totalCompanies: number; activeCompanies: number; pendingCompanies: number; suspendedCompanies: number;
  totalUsers: number; trialSubscriptions: number; activeSubscriptions: number; openSupportTickets: number;
  totalSubscriptionRevenueInr: number;
}

interface PlatformCompany {
  id: string; name: string; slug: string; businessCategory: string; ownerName: string;
  email: string; phone: string; city: string; state: string; status: string;
  planName: string; usersCount: number; createdAt: string;
}

export const PlatformDashboardPage: React.FC = () => {
  const { data, isLoading } = useQuery({
    queryKey: ['platform-analytics'],
    queryFn: () => unwrap<PlatformAnalytics>(api.get('/platform/analytics')),
  });
  if (isLoading || !data) return <LoadingState />;
  return (
    <div className="space-y-5">
      <PageHeader title="Platform Super Admin" subtitle="Monitor registered companies, SaaS subscriptions, revenue, and support load" />
      <div className="grid grid-cols-2 lg:grid-cols-4 gap-4">
        <StatCard label="Registered Companies" value={data.totalCompanies} accent="blue" />
        <StatCard label="Active Companies" value={data.activeCompanies} accent="emerald" />
        <StatCard label="Total Platform Users" value={data.totalUsers} accent="slate" />
        <StatCard label="Subscription Revenue" value={formatINR(data.totalSubscriptionRevenueInr)} accent="emerald" />
        <StatCard label="Pending Approvals" value={data.pendingCompanies} accent="amber" />
        <StatCard label="Suspended Workspaces" value={data.suspendedCompanies} accent="red" />
        <StatCard label="Active / Trial Subs" value={`${data.activeSubscriptions} / ${data.trialSubscriptions}`} accent="blue" />
        <StatCard label="Open Support Tickets" value={data.openSupportTickets} accent="amber" />
      </div>
    </div>
  );
};

export const PlatformCompaniesPage: React.FC = () => {
  const qc = useQueryClient();
  const toast = useToast();
  const { data, isLoading } = useQuery({
    queryKey: ['platform-companies'],
    queryFn: () => unwrap<PageResponse<PlatformCompany>>(api.get('/platform/companies', { params: { size: 50 } })),
  });

  const statusMut = useMutation({
    mutationFn: ({ id, status }: { id: string; status: string }) => api.patch(`/platform/companies/${id}/status`, null, { params: { status } }),
    onSuccess: () => {
      qc.invalidateQueries({ queryKey: ['platform-companies'] });
      toast.success('Company status updated.');
    },
    onError: (err) => toast.error(getApiError(err)),
  });

  return (
    <div className="space-y-4">
      <PageHeader title="Registered Companies" subtitle="Approve, activate, or suspend isolated tenant workspaces" />
      <Card className="overflow-hidden">
        {isLoading ? <LoadingState /> : (
          <div className="overflow-x-auto">
            <table className="w-full text-sm">
              <thead className="bg-slate-50 text-xs text-slate-500 text-left">
                <tr><th className="px-4 py-3">Company</th><th className="px-4 py-3">Owner</th><th className="px-4 py-3">Location</th><th className="px-4 py-3">Plan / Users</th><th className="px-4 py-3">Status</th><th className="px-4 py-3 text-right">Action</th></tr>
              </thead>
              <tbody className="divide-y divide-slate-100">
                {(data?.content ?? []).map((c) => (
                  <tr key={c.id}>
                    <td className="px-4 py-3"><div className="font-medium text-slate-900">{c.name}</div><div className="text-[11px] text-slate-400">{c.businessCategory} · Joined {formatDateIST(c.createdAt)}</div></td>
                    <td className="px-4 py-3 text-xs"><div>{c.ownerName}</div><div className="text-slate-400">{c.email}</div></td>
                    <td className="px-4 py-3 text-xs text-slate-600">{c.city}, {c.state}</td>
                    <td className="px-4 py-3 text-xs">{c.planName} · {c.usersCount} users</td>
                    <td className="px-4 py-3"><StatusBadge status={c.status} /></td>
                    <td className="px-4 py-3 text-right">
                      {c.status === 'ACTIVE' ? (
                        <Button size="sm" variant="danger" onClick={() => statusMut.mutate({ id: c.id, status: 'SUSPENDED' })}>Suspend</Button>
                      ) : (
                        <Button size="sm" onClick={() => statusMut.mutate({ id: c.id, status: 'ACTIVE' })}>Activate</Button>
                      )}
                    </td>
                  </tr>
                ))}
              </tbody>
            </table>
          </div>
        )}
      </Card>
    </div>
  );
};

export const PlatformPlansPage: React.FC = () => {
  const { data: plans, isLoading } = useQuery({
    queryKey: ['platform-plans'],
    queryFn: () => unwrap<PlanDto[]>(api.get('/platform/plans')),
  });
  return (
    <div className="space-y-4">
      <PageHeader title="Subscription Plans" subtitle="Configurable plan limits enforced across every tenant backend API" />
      {isLoading ? <LoadingState /> : (
        <div className="grid sm:grid-cols-2 lg:grid-cols-4 gap-4">
          {(plans ?? []).map((p) => (
            <Card key={p.id} className="p-5 space-y-2 text-xs">
              <div className="flex justify-between"><h3 className="text-base font-semibold text-slate-900">{p.name}</h3><StatusBadge status={p.active ? 'ACTIVE' : 'INACTIVE'} /></div>
              <div className="text-xl font-bold tabular-nums">{formatINR(p.monthlyPriceInr)}/mo</div>
              <div className="text-slate-500">Yearly: {formatINR(p.yearlyPriceInr)}</div>
              <div className="border-t pt-2 space-y-1 text-slate-600">
                <div>Max Technicians: <strong>{p.maxTechnicians}</strong></div>
                <div>Max Monthly Jobs: <strong>{p.maxMonthlyJobs}</strong></div>
                <div>Max Customers: <strong>{p.maxCustomers}</strong></div>
                <div>Max Users: <strong>{p.maxUsers}</strong></div>
              </div>
            </Card>
          ))}
        </div>
      )}
    </div>
  );
};

export const PlatformSettingsPage: React.FC = () => {
  const toast = useToast();
  const qc = useQueryClient();
  const [newKey, setNewKey] = useState('');
  const [newVal, setNewVal] = useState('');
  const { data } = useQuery({
    queryKey: ['platform-settings'],
    queryFn: () => unwrap<{ key: string; value: string; description?: string }[]>(api.get('/platform/settings')),
  });
  const saveMut = useMutation({
    mutationFn: () => api.put('/platform/settings', { key: newKey, value: newVal }),
    onSuccess: () => { qc.invalidateQueries({ queryKey: ['platform-settings'] }); setNewKey(''); setNewVal(''); toast.success('Setting saved.'); },
  });
  return (
    <div className="space-y-4 max-w-2xl">
      <PageHeader title="Platform Settings" subtitle="Global branding, trial policy, and platform defaults" />
      <Card className="divide-y">
        {(data ?? []).map((s) => (
          <div key={s.key} className="px-4 py-3 flex justify-between text-xs">
            <div><div className="font-semibold text-slate-800">{s.key}</div><div className="text-slate-400">{s.description}</div></div>
            <div className="font-mono text-slate-700">{s.value}</div>
          </div>
        ))}
      </Card>
      <Card className="p-4">
        <form onSubmit={(e) => { e.preventDefault(); saveMut.mutate(); }} className="flex flex-col sm:flex-row gap-2">
          <Field label="Setting Key"><input required value={newKey} onChange={(e) => setNewKey(e.target.value)} className={inputClass} placeholder="DEFAULT_TRIAL_DAYS" /></Field>
          <Field label="Value"><input required value={newVal} onChange={(e) => setNewVal(e.target.value)} className={inputClass} placeholder="14" /></Field>
          <div className="self-end"><Button type="submit" loading={saveMut.isPending}>Update</Button></div>
        </form>
      </Card>
    </div>
  );
};
