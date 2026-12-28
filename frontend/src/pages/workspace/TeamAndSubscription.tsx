import React, { useState } from 'react';
import { useMutation, useQuery, useQueryClient } from '@tanstack/react-query';
import { Plus, CheckCircle2 } from 'lucide-react';
import { api, getApiError, unwrap } from '../../api/client';
import { PlanDto } from '../../types';
import { useToast } from '../../context/ToastContext';
import { formatDateIST, formatDateTimeIST, formatINR } from '../../lib/format';
import { Button, Card, Field, inputClass, LoadingState, Modal, PageHeader, StatusBadge } from '../../components/ui';

interface TeamMember {
  id: string; fullName: string; email: string; phone?: string; status: string;
  roles: string[]; lastLoginAt?: string; createdAt: string;
}

export const TeamPage: React.FC = () => {
  const qc = useQueryClient();
  const toast = useToast();
  const [open, setOpen] = useState(false);
  const [form, setForm] = useState({ fullName: '', email: '', phone: '', password: '', role: 'DISPATCHER' });

  const { data: team, isLoading } = useQuery({
    queryKey: ['team-members'],
    queryFn: () => unwrap<TeamMember[]>(api.get('/users')),
  });

  const addMut = useMutation({
    mutationFn: () => api.post('/users', form),
    onSuccess: () => {
      qc.invalidateQueries({ queryKey: ['team-members'] });
      toast.success('Team member created.');
      setOpen(false);
      setForm({ fullName: '', email: '', phone: '', password: '', role: 'DISPATCHER' });
    },
    onError: (err) => toast.error(getApiError(err)),
  });

  return (
    <div className="space-y-4">
      <PageHeader
        title="Team Management"
        subtitle="Add admins, dispatchers, and technicians with strict role-based permissions"
        actions={<Button onClick={() => setOpen(true)}><Plus className="w-4 h-4" /> Add Employee</Button>}
      />
      <Card className="overflow-hidden">
        {isLoading ? <LoadingState /> : (
          <div className="overflow-x-auto">
            <table className="w-full text-sm">
              <thead className="bg-slate-50 text-xs text-slate-500 text-left">
                <tr><th className="px-4 py-3">Name</th><th className="px-4 py-3">Email / Phone</th><th className="px-4 py-3">Role</th><th className="px-4 py-3">Last Login</th><th className="px-4 py-3">Status</th></tr>
              </thead>
              <tbody className="divide-y divide-slate-100">
                {(team ?? []).map((u) => (
                  <tr key={u.id}>
                    <td className="px-4 py-3 font-medium text-slate-900">{u.fullName}</td>
                    <td className="px-4 py-3 text-xs text-slate-600">{u.email}{u.phone ? ` · ${u.phone}` : ''}</td>
                    <td className="px-4 py-3 text-xs font-medium text-brand-700">{u.roles.join(', ')}</td>
                    <td className="px-4 py-3 text-xs text-slate-400">{u.lastLoginAt ? formatDateTimeIST(u.lastLoginAt) : 'Never'}</td>
                    <td className="px-4 py-3"><StatusBadge status={u.status} /></td>
                  </tr>
                ))}
              </tbody>
            </table>
          </div>
        )}
      </Card>

      <Modal open={open} onClose={() => setOpen(false)} title="Add Team Member" size="md">
        <form onSubmit={(e) => { e.preventDefault(); addMut.mutate(); }} className="space-y-3.5">
          <Field label="Full Name" required><input required value={form.fullName} onChange={(e) => setForm({ ...form, fullName: e.target.value })} className={inputClass} /></Field>
          <Field label="Email" required><input type="email" required value={form.email} onChange={(e) => setForm({ ...form, email: e.target.value })} className={inputClass} /></Field>
          <Field label="Phone"><input value={form.phone} onChange={(e) => setForm({ ...form, phone: e.target.value })} className={inputClass} /></Field>
          <Field label="Role" required>
            <select value={form.role} onChange={(e) => setForm({ ...form, role: e.target.value })} className={inputClass}>
              <option value="ADMIN">Admin</option>
              <option value="DISPATCHER">Dispatcher</option>
              <option value="TECHNICIAN">Technician</option>
            </select>
          </Field>
          <Field label="Temporary Password" required hint="Minimum 8 characters"><input type="password" required minLength={8} value={form.password} onChange={(e) => setForm({ ...form, password: e.target.value })} className={inputClass} /></Field>
          <div className="flex justify-end gap-2 pt-2"><Button type="button" variant="secondary" onClick={() => setOpen(false)}>Cancel</Button><Button type="submit" loading={addMut.isPending}>Create Account</Button></div>
        </form>
      </Modal>
    </div>
  );
};

interface CurrentSub {
  status: string; billingCycle: string; startDate: string; endDate: string; renewalDate: string;
  plan: PlanDto;
  usage: { techniciansUsed: number; techniciansLimit: number; monthlyJobsUsed: number; monthlyJobsLimit: number; customersUsed: number; customersLimit: number; usersUsed: number; usersLimit: number };
}

export const SubscriptionPage: React.FC = () => {
  const qc = useQueryClient();
  const toast = useToast();
  const [cycle, setCycle] = useState<'MONTHLY' | 'YEARLY'>('MONTHLY');

  const { data: current, isLoading } = useQuery({
    queryKey: ['current-subscription'],
    queryFn: () => unwrap<CurrentSub>(api.get('/subscriptions/current')),
  });
  const { data: plans } = useQuery({
    queryKey: ['public-plans'],
    queryFn: () => unwrap<PlanDto[]>(api.get('/subscriptions/plans')),
  });

  const switchMut = useMutation({
    mutationFn: (planId: string) => api.post('/subscriptions/change-plan', { planId, billingCycle: cycle, paymentMethod: 'TEST_MODE' }),
    onSuccess: () => {
      qc.invalidateQueries({ queryKey: ['current-subscription'] });
      toast.success('Subscription plan updated!');
    },
    onError: (err) => toast.error(getApiError(err)),
  });

  if (isLoading || !current) return <LoadingState />;

  const meters = [
    { label: 'Technicians', used: current.usage.techniciansUsed, limit: current.usage.techniciansLimit },
    { label: 'Monthly Jobs', used: current.usage.monthlyJobsUsed, limit: current.usage.monthlyJobsLimit },
    { label: 'Customers', used: current.usage.customersUsed, limit: current.usage.customersLimit },
    { label: 'Team Users', used: current.usage.usersUsed, limit: current.usage.usersLimit },
  ];

  return (
    <div className="space-y-5">
      <PageHeader title="Subscription & Plan Limits" subtitle="Usage limits are enforced automatically on the backend" />
      <Card className="p-5">
        <div className="flex flex-wrap items-center justify-between gap-3 mb-4">
          <div>
            <div className="flex items-center gap-2"><h2 className="text-lg font-semibold text-slate-900">{current.plan.name} Plan</h2><StatusBadge status={current.status} /></div>
            <p className="text-xs text-slate-500 mt-0.5">Cycle: {current.billingCycle} · Valid until {formatDateIST(current.endDate)}</p>
          </div>
          <div className="flex gap-1 bg-slate-100 p-1 rounded-lg text-xs">
            <button onClick={() => setCycle('MONTHLY')} className={`px-3 py-1 rounded-md font-medium ${cycle === 'MONTHLY' ? 'bg-white shadow-sm text-slate-900' : 'text-slate-600'}`}>Monthly</button>
            <button onClick={() => setCycle('YEARLY')} className={`px-3 py-1 rounded-md font-medium ${cycle === 'YEARLY' ? 'bg-white shadow-sm text-slate-900' : 'text-slate-600'}`}>Yearly (Save ~17%)</button>
          </div>
        </div>
        <div className="grid sm:grid-cols-2 lg:grid-cols-4 gap-4">
          {meters.map((m) => {
            const pct = Math.min(100, Math.round((m.used / Math.max(1, m.limit)) * 100));
            return (
              <div key={m.label} className="rounded-lg border border-slate-100 p-3 bg-slate-50">
                <div className="flex justify-between text-xs"><span className="font-medium text-slate-700">{m.label}</span><span className="tabular-nums text-slate-500">{m.used} / {m.limit}</span></div>
                <div className="h-2 bg-slate-200 rounded-full mt-2 overflow-hidden">
                  <div className={`h-full rounded-full ${pct > 85 ? 'bg-red-500' : 'bg-brand-600'}`} style={{ width: `${pct}%` }} />
                </div>
              </div>
            );
          })}
        </div>
      </Card>

      <div className="grid sm:grid-cols-2 lg:grid-cols-4 gap-4">
        {(plans ?? []).map((p) => {
          const isCurrent = p.id === current.plan.id;
          let feats: string[] = [];
          try { feats = p.featuresJson ? JSON.parse(p.featuresJson) : []; } catch { feats = []; }
          return (
            <Card key={p.id} className={`p-5 flex flex-col ${isCurrent ? 'ring-2 ring-brand-500 border-brand-500' : ''}`}>
              <h3 className="font-semibold text-slate-900">{p.name}</h3>
              <div className="mt-2 text-2xl font-bold tabular-nums">{formatINR(cycle === 'YEARLY' ? p.yearlyPriceInr : p.monthlyPriceInr)}<span className="text-xs font-normal text-slate-500">/{cycle === 'YEARLY' ? 'yr' : 'mo'}</span></div>
              <ul className="mt-4 space-y-1.5 text-xs text-slate-600 flex-1">
                {feats.map((f) => <li key={f} className="flex items-start gap-1.5"><CheckCircle2 className="w-3.5 h-3.5 text-emerald-600 shrink-0 mt-0.5" />{f}</li>)}
              </ul>
              <Button className="mt-4 w-full" size="sm" variant={isCurrent ? 'secondary' : 'primary'} disabled={isCurrent} loading={switchMut.isPending} onClick={() => switchMut.mutate(p.id)}>
                {isCurrent ? 'Current Plan' : `Switch to ${p.name}`}
              </Button>
            </Card>
          );
        })}
      </div>
    </div>
  );
};
