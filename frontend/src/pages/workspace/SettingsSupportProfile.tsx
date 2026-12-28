import React, { useEffect, useState } from 'react';
import { useMutation, useQuery, useQueryClient } from '@tanstack/react-query';
import { Save, Plus, Send } from 'lucide-react';
import { api, getApiError, unwrap } from '../../api/client';
import { useToast } from '../../context/ToastContext';
import { useAuth } from '../../context/AuthContext';
import { formatDateTimeIST } from '../../lib/format';
import { Button, Card, Field, inputClass, LoadingState, Modal, PageHeader, StatusBadge } from '../../components/ui';

export const SettingsPage: React.FC = () => {
  const toast = useToast();
  const qc = useQueryClient();
  const [form, setForm] = useState<Record<string, string | number | boolean>>({});

  const { data, isLoading } = useQuery({
    queryKey: ['company-settings'],
    queryFn: () => unwrap<Record<string, string | number | boolean>>(api.get('/settings')),
  });

  useEffect(() => {
    if (data) setForm(data);
  }, [data]);

  const saveMut = useMutation({
    mutationFn: () => api.put('/settings', form),
    onSuccess: () => {
      qc.invalidateQueries({ queryKey: ['company-settings'] });
      toast.success('Settings saved.');
    },
    onError: (err) => toast.error(getApiError(err)),
  });

  if (isLoading) return <LoadingState />;

  return (
    <div className="space-y-4">
      <PageHeader title="Company Settings" subtitle="Invoice prefix, GST rules, UPI/bank details, working hours, and privacy policies" />
      <form onSubmit={(e) => { e.preventDefault(); saveMut.mutate(); }} className="space-y-4">
        <Card className="p-5 grid sm:grid-cols-2 lg:grid-cols-3 gap-4">
          <Field label="Invoice Prefix"><input value={String(form.invoicePrefix ?? 'INV')} onChange={(e) => setForm({ ...form, invoicePrefix: e.target.value.toUpperCase() })} className={inputClass} /></Field>
          <Field label="Default GST Rate (%)"><input type="number" step="0.5" value={String(form.defaultGstRate ?? 18)} onChange={(e) => setForm({ ...form, defaultGstRate: Number(e.target.value) })} className={inputClass} /></Field>
          <Field label="Default GST Mode">
            <select value={String(form.defaultGstMode ?? 'TAX_EXCLUSIVE')} onChange={(e) => setForm({ ...form, defaultGstMode: e.target.value })} className={inputClass}>
              <option value="TAX_EXCLUSIVE">Tax Exclusive</option>
              <option value="TAX_INCLUSIVE">Tax Inclusive</option>
              <option value="EXEMPT">Tax Exempt</option>
            </select>
          </Field>
          <Field label="Place of Supply State"><input value={String(form.placeOfSupplyState ?? '')} onChange={(e) => setForm({ ...form, placeOfSupplyState: e.target.value })} className={inputClass} /></Field>
          <Field label="Business UPI ID"><input value={String(form.paymentUpiId ?? '')} onChange={(e) => setForm({ ...form, paymentUpiId: e.target.value })} className={inputClass} placeholder="yourbusiness@upi" /></Field>
          <Field label="Service PIN Codes"><input value={String(form.servicePinCodes ?? '')} onChange={(e) => setForm({ ...form, servicePinCodes: e.target.value })} className={inputClass} placeholder="431401,431402" /></Field>
          <Field label="Working Hours Start"><input type="time" value={String(form.workingHoursStart ?? '09:00')} onChange={(e) => setForm({ ...form, workingHoursStart: e.target.value })} className={inputClass} /></Field>
          <Field label="Working Hours End"><input type="time" value={String(form.workingHoursEnd ?? '19:00')} onChange={(e) => setForm({ ...form, workingHoursEnd: e.target.value })} className={inputClass} /></Field>
          <Field label="Slot Duration (min)"><input type="number" value={String(form.slotDurationMinutes ?? 60)} onChange={(e) => setForm({ ...form, slotDurationMinutes: Number(e.target.value) })} className={inputClass} /></Field>
          <div className="sm:col-span-2 lg:col-span-3 flex flex-wrap gap-6 pt-2 text-xs text-slate-700">
            <label className="inline-flex items-center gap-2"><input type="checkbox" checked={Boolean(form.taxRegistered)} onChange={(e) => setForm({ ...form, taxRegistered: e.target.checked })} /> GST Registered Business</label>
            <label className="inline-flex items-center gap-2"><input type="checkbox" checked={Boolean(form.cashPaymentEnabled)} onChange={(e) => setForm({ ...form, cashPaymentEnabled: e.target.checked })} /> Allow Cash Payments</label>
            <label className="inline-flex items-center gap-2"><input type="checkbox" checked={Boolean(form.locationTrackingEnabled)} onChange={(e) => setForm({ ...form, locationTrackingEnabled: e.target.checked })} /> Enable Consent-Based Tech GPS Tracking</label>
            <label className="inline-flex items-center gap-2"><input type="checkbox" checked={Boolean(form.whatsappOptInEnabled)} onChange={(e) => setForm({ ...form, whatsappOptInEnabled: e.target.checked })} /> Enable WhatsApp Opt-In Messaging</label>
          </div>
          <div className="sm:col-span-2 lg:col-span-3">
            <Field label="Invoice Terms"><textarea rows={2} value={String(form.invoiceTerms ?? '')} onChange={(e) => setForm({ ...form, invoiceTerms: e.target.value })} className={inputClass} /></Field>
          </div>
        </Card>
        <div className="flex justify-end"><Button type="submit" loading={saveMut.isPending}><Save className="w-4 h-4" /> Save Settings</Button></div>
      </form>
    </div>
  );
};

interface Ticket {
  id: string; ticketNumber: string; category: string; priority: string; subject: string;
  description: string; status: string; createdAt: string;
  replies: { id: string; authorName: string; authorRole?: string; message: string; createdAt: string }[];
}

export const SupportPage: React.FC = () => {
  const qc = useQueryClient();
  const toast = useToast();
  const [open, setOpen] = useState(false);
  const [selected, setSelected] = useState<Ticket | null>(null);
  const [reply, setReply] = useState('');
  const [form, setForm] = useState({ category: 'General', priority: 'MEDIUM', subject: '', description: '' });

  const { data: tickets, isLoading } = useQuery({
    queryKey: ['support-tickets'],
    queryFn: () => unwrap<Ticket[]>(api.get('/support/tickets')),
  });

  const createMut = useMutation({
    mutationFn: () => api.post('/support/tickets', form),
    onSuccess: () => {
      qc.invalidateQueries({ queryKey: ['support-tickets'] });
      toast.success('Support ticket created.');
      setOpen(false);
      setForm({ category: 'General', priority: 'MEDIUM', subject: '', description: '' });
    },
    onError: (err) => toast.error(getApiError(err)),
  });

  const replyMut = useMutation({
    mutationFn: () => api.post(`/support/tickets/${selected?.id}/replies`, { message: reply }),
    onSuccess: () => {
      qc.invalidateQueries({ queryKey: ['support-tickets'] });
      setReply('');
      toast.success('Reply posted.');
      setSelected(null);
    },
  });

  return (
    <div className="space-y-4">
      <PageHeader
        title="Help & Support"
        subtitle="Create tickets and track responses from the TaskOrbit platform team"
        actions={<Button onClick={() => setOpen(true)}><Plus className="w-4 h-4" /> New Ticket</Button>}
      />
      <Card className="overflow-hidden">
        {isLoading ? <LoadingState /> : (
          <div className="divide-y divide-slate-100">
            {(tickets ?? []).map((t) => (
              <div key={t.id} onClick={() => setSelected(t)} className="flex flex-wrap items-center justify-between gap-2 px-5 py-3.5 hover:bg-slate-50 cursor-pointer">
                <div>
                  <div className="text-sm font-medium text-slate-900">{t.ticketNumber} · {t.subject}</div>
                  <div className="text-xs text-slate-500">{t.category} · {formatDateTimeIST(t.createdAt)} · {t.replies.length} replies</div>
                </div>
                <div className="flex items-center gap-2"><StatusBadge status={t.priority} /><StatusBadge status={t.status} /></div>
              </div>
            ))}
          </div>
        )}
      </Card>

      <Modal open={open} onClose={() => setOpen(false)} title="Create Support Ticket" size="md">
        <form onSubmit={(e) => { e.preventDefault(); createMut.mutate(); }} className="space-y-3.5">
          <div className="grid grid-cols-2 gap-3">
            <Field label="Category"><select value={form.category} onChange={(e) => setForm({ ...form, category: e.target.value })} className={inputClass}><option>General</option><option>Billing</option><option>Integrations</option><option>Technical</option></select></Field>
            <Field label="Priority"><select value={form.priority} onChange={(e) => setForm({ ...form, priority: e.target.value })} className={inputClass}><option value="LOW">Low</option><option value="MEDIUM">Medium</option><option value="HIGH">High</option></select></Field>
          </div>
          <Field label="Subject" required><input required value={form.subject} onChange={(e) => setForm({ ...form, subject: e.target.value })} className={inputClass} /></Field>
          <Field label="Description" required><textarea rows={4} required value={form.description} onChange={(e) => setForm({ ...form, description: e.target.value })} className={inputClass} /></Field>
          <div className="flex justify-end gap-2"><Button type="button" variant="secondary" onClick={() => setOpen(false)}>Cancel</Button><Button type="submit" loading={createMut.isPending}>Submit Ticket</Button></div>
        </form>
      </Modal>

      <Modal open={Boolean(selected)} onClose={() => setSelected(null)} title={selected ? `${selected.ticketNumber} · ${selected.subject}` : ''} size="lg">
        {selected && (
          <div className="space-y-4 text-xs">
            <p className="text-slate-700 bg-slate-50 p-3 rounded-lg">{selected.description}</p>
            <div className="space-y-2 max-h-60 overflow-y-auto">
              {selected.replies.map((r) => (
                <div key={r.id} className="border rounded-lg p-3">
                  <div className="font-semibold text-slate-800">{r.authorName} <span className="font-normal text-slate-400">({r.authorRole}) · {formatDateTimeIST(r.createdAt)}</span></div>
                  <p className="text-slate-600 mt-1">{r.message}</p>
                </div>
              ))}
            </div>
            <div className="flex gap-2">
              <input value={reply} onChange={(e) => setReply(e.target.value)} placeholder="Type your reply..." className={inputClass} />
              <Button disabled={!reply.trim()} loading={replyMut.isPending} onClick={() => replyMut.mutate()}><Send className="w-4 h-4" /> Reply</Button>
            </div>
          </div>
        )}
      </Modal>
    </div>
  );
};

export const ProfilePage: React.FC = () => {
  const { user, refreshProfile } = useAuth();
  const toast = useToast();
  const [fullName, setFullName] = useState(user?.fullName ?? '');
  const [phone, setPhone] = useState(user?.phone ?? '');
  const [currentPassword, setCurrentPassword] = useState('');
  const [newPassword, setNewPassword] = useState('');

  const saveProfile = async (e: React.FormEvent) => {
    e.preventDefault();
    try {
      await api.put('/auth/profile', { fullName, phone });
      await refreshProfile();
      toast.success('Profile updated.');
    } catch (err) {
      toast.error(getApiError(err));
    }
  };

  const changePwd = async (e: React.FormEvent) => {
    e.preventDefault();
    try {
      await api.post('/auth/change-password', { currentPassword, newPassword });
      setCurrentPassword('');
      setNewPassword('');
      toast.success('Password changed.');
    } catch (err) {
      toast.error(getApiError(err));
    }
  };

  return (
    <div className="space-y-5 max-w-2xl">
      <PageHeader title="My Profile & Security" subtitle="Manage your personal information and account password" />
      <Card className="p-5">
        <form onSubmit={saveProfile} className="space-y-4">
          <Field label="Email"><input disabled value={user?.email ?? ''} className={inputClass} /></Field>
          <Field label="Full Name" required><input required value={fullName} onChange={(e) => setFullName(e.target.value)} className={inputClass} /></Field>
          <Field label="Phone"><input value={phone} onChange={(e) => setPhone(e.target.value)} className={inputClass} /></Field>
          <Button type="submit">Save Profile</Button>
        </form>
      </Card>
      <Card className="p-5">
        <h2 className="text-sm font-semibold text-slate-900 mb-3">Change Password</h2>
        <form onSubmit={changePwd} className="space-y-4">
          <Field label="Current Password" required><input type="password" required value={currentPassword} onChange={(e) => setCurrentPassword(e.target.value)} className={inputClass} /></Field>
          <Field label="New Password" required hint="Minimum 8 characters"><input type="password" required minLength={8} value={newPassword} onChange={(e) => setNewPassword(e.target.value)} className={inputClass} /></Field>
          <Button type="submit" variant="secondary">Update Password</Button>
        </form>
      </Card>
    </div>
  );
};
