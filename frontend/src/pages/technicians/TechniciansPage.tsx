import React, { useState } from 'react';
import { useMutation, useQuery, useQueryClient } from '@tanstack/react-query';
import { Plus, Star, MapPin, ShieldCheck, ShieldOff } from 'lucide-react';
import { api, getApiError, unwrap } from '../../api/client';
import { PageResponse, Technician } from '../../types';
import { useToast } from '../../context/ToastContext';
import { Button, Card, EmptyState, Field, inputClass, LoadingState, Modal, PageHeader, StatusBadge } from '../../components/ui';

export const TechniciansPage: React.FC = () => {
  const qc = useQueryClient();
  const toast = useToast();
  const [modalOpen, setModalOpen] = useState(false);
  const [form, setForm] = useState({
    fullName: '', phone: '', email: '', experienceYears: '2', workingArea: '',
    pinCodesServed: '431401', skillsText: 'AC Repair, Plumbing', createLoginAccount: false, loginPassword: '',
  });

  const { data, isLoading } = useQuery({
    queryKey: ['technicians'],
    queryFn: () => unwrap<PageResponse<Technician>>(api.get('/technicians', { params: { size: 50 } })),
  });

  const createMut = useMutation({
    mutationFn: () =>
      unwrap(
        api.post('/technicians', {
          fullName: form.fullName,
          phone: form.phone,
          email: form.email || null,
          experienceYears: Number(form.experienceYears || 0),
          workingArea: form.workingArea,
          pinCodesServed: form.pinCodesServed,
          skills: form.skillsText.split(',').map((s) => s.trim()).filter(Boolean),
          createLoginAccount: form.createLoginAccount,
          loginPassword: form.loginPassword || null,
        })
      ),
    onSuccess: () => {
      qc.invalidateQueries({ queryKey: ['technicians'] });
      toast.success('Technician added.');
      setModalOpen(false);
    },
    onError: (err) => toast.error(getApiError(err)),
  });

  const availMut = useMutation({
    mutationFn: ({ id, availabilityStatus }: { id: string; availabilityStatus: string }) =>
      api.patch(`/technicians/${id}/availability`, { availabilityStatus }),
    onSuccess: () => {
      qc.invalidateQueries({ queryKey: ['technicians'] });
      toast.success('Availability updated.');
    },
    onError: (err) => toast.error(getApiError(err)),
  });

  return (
    <div className="space-y-4">
      <PageHeader
        title="Technicians"
        subtitle="Manage field technicians, skills, served PIN codes, and consent-gated tracking"
        actions={<Button onClick={() => setModalOpen(true)}><Plus className="w-4 h-4" /> Add Technician</Button>}
      />

      {isLoading ? <LoadingState /> : !data || data.content.length === 0 ? (
        <Card><EmptyState title="No technicians added" description="Add technicians with skills and PIN coverage to start dispatching jobs." /></Card>
      ) : (
        <div className="grid md:grid-cols-2 lg:grid-cols-3 gap-4">
          {data.content.map((t) => (
            <Card key={t.id} className="p-5 flex flex-col gap-3">
              <div className="flex items-start justify-between gap-2">
                <div>
                  <h3 className="text-sm font-semibold text-slate-900">{t.fullName}</h3>
                  <p className="text-xs text-slate-500">{t.phone} {t.email ? `· ${t.email}` : ''}</p>
                </div>
                <StatusBadge status={t.availabilityStatus} />
              </div>

              <div className="flex flex-wrap gap-1.5">
                {t.skills.map((sk) => (
                  <span key={sk} className="px-2 py-0.5 text-[11px] font-medium bg-slate-100 text-slate-700 rounded-md">{sk}</span>
                ))}
              </div>

              <div className="grid grid-cols-3 gap-2 pt-2 border-t border-slate-100 text-xs">
                <div><span className="text-slate-400">Active</span><div className="font-semibold text-slate-900">{t.activeJobs}</div></div>
                <div><span className="text-slate-400">Done</span><div className="font-semibold text-slate-900">{t.completedJobs}</div></div>
                <div>
                  <span className="text-slate-400">Rating</span>
                  <div className="font-semibold text-slate-900 inline-flex items-center gap-0.5">
                    <Star className="w-3 h-3 text-amber-500 fill-amber-500" /> {Number(t.ratingAvg || 0).toFixed(1)}
                  </div>
                </div>
              </div>

              <div className="text-xs text-slate-500 space-y-1">
                <div className="flex items-center gap-1.5"><MapPin className="w-3.5 h-3.5 shrink-0" /> Area: {t.workingArea || '—'} (PIN: {t.pinCodesServed || '—'})</div>
                <div className="flex items-center gap-1.5">
                  {t.locationTrackingConsent ? (
                    <span className="text-emerald-700 inline-flex items-center gap-1"><ShieldCheck className="w-3.5 h-3.5" /> GPS consent granted</span>
                  ) : (
                    <span className="text-slate-400 inline-flex items-center gap-1"><ShieldOff className="w-3.5 h-3.5" /> GPS tracking off</span>
                  )}
                </div>
              </div>

              <div className="pt-2 border-t border-slate-100 flex items-center justify-between gap-2">
                <span className="text-[11px] text-slate-400">{t.experienceYears} yrs exp</span>
                <select
                  value={t.availabilityStatus}
                  onChange={(e) => availMut.mutate({ id: t.id, availabilityStatus: e.target.value })}
                  className="text-xs border border-slate-200 rounded-md px-2 py-1 bg-white"
                >
                  <option value="AVAILABLE">Available</option>
                  <option value="BUSY">Busy</option>
                  <option value="OFF_DUTY">Off Duty</option>
                  <option value="ON_LEAVE">On Leave</option>
                </select>
              </div>
            </Card>
          ))}
        </div>
      )}

      <Modal open={modalOpen} onClose={() => setModalOpen(false)} title="Add Technician" size="lg">
        <form onSubmit={(e) => { e.preventDefault(); createMut.mutate(); }} className="grid sm:grid-cols-2 gap-3.5">
          <Field label="Full Name" required><input required value={form.fullName} onChange={(e) => setForm({ ...form, fullName: e.target.value })} className={inputClass} /></Field>
          <Field label="Mobile Number" required><input required value={form.phone} onChange={(e) => setForm({ ...form, phone: e.target.value })} className={inputClass} /></Field>
          <Field label="Email"><input type="email" value={form.email} onChange={(e) => setForm({ ...form, email: e.target.value })} className={inputClass} /></Field>
          <Field label="Experience (Years)"><input type="number" step="0.5" value={form.experienceYears} onChange={(e) => setForm({ ...form, experienceYears: e.target.value })} className={inputClass} /></Field>
          <Field label="Working Area"><input value={form.workingArea} onChange={(e) => setForm({ ...form, workingArea: e.target.value })} className={inputClass} placeholder="Station Road & Vasmat Road" /></Field>
          <Field label="PIN Codes Served (comma separated)"><input value={form.pinCodesServed} onChange={(e) => setForm({ ...form, pinCodesServed: e.target.value })} className={inputClass} placeholder="431401,431402" /></Field>
          <div className="sm:col-span-2">
            <Field label="Skills (comma separated)"><input value={form.skillsText} onChange={(e) => setForm({ ...form, skillsText: e.target.value })} className={inputClass} placeholder="AC Repair, AC Installation, HVAC" /></Field>
          </div>
          <div className="sm:col-span-2 flex items-center gap-2 text-xs text-slate-700">
            <input type="checkbox" id="techLogin" checked={form.createLoginAccount} onChange={(e) => setForm({ ...form, createLoginAccount: e.target.checked })} />
            <label htmlFor="techLogin">Create mobile app login account for this technician</label>
          </div>
          {form.createLoginAccount && (
            <div className="sm:col-span-2">
              <Field label="Temporary Login Password" required hint="Min 8 characters"><input type="password" minLength={8} required value={form.loginPassword} onChange={(e) => setForm({ ...form, loginPassword: e.target.value })} className={inputClass} /></Field>
            </div>
          )}
          <div className="sm:col-span-2 flex justify-end gap-2 pt-2">
            <Button type="button" variant="secondary" onClick={() => setModalOpen(false)}>Cancel</Button>
            <Button type="submit" loading={createMut.isPending}>Add Technician</Button>
          </div>
        </form>
      </Modal>
    </div>
  );
};
