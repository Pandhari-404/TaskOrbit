import React, { useState } from 'react';
import { useMutation, useQuery, useQueryClient } from '@tanstack/react-query';
import { Plus, ArrowRightCircle, Check, X, Calendar } from 'lucide-react';
import { api, getApiError, unwrap } from '../../api/client';
import { Booking, Customer, PageResponse, ServiceItem, Technician } from '../../types';
import { useToast } from '../../context/ToastContext';
import { formatDateIST, formatINR, todayISO } from '../../lib/format';
import {
  Button, Card, EmptyState, Field, inputClass, LoadingState, Modal, PageHeader, Pagination, StatusBadge,
} from '../../components/ui';

export const BookingsPage: React.FC = () => {
  const qc = useQueryClient();
  const toast = useToast();
  const [statusFilter, setStatusFilter] = useState('');
  const [page, setPage] = useState(0);
  const [createOpen, setCreateOpen] = useState(false);
  const [convertTarget, setConvertTarget] = useState<Booking | null>(null);
  const [convertTechId, setConvertTechId] = useState('');
  const [convertPriority, setConvertPriority] = useState('MEDIUM');
  const [form, setForm] = useState({
    customerId: '', serviceId: '', scheduledDate: todayISO(),
    preferredTimeSlot: '10:00 - 11:00', problemDescription: '',
  });

  const { data, isLoading } = useQuery({
    queryKey: ['bookings', statusFilter, page],
    queryFn: () =>
      unwrap<PageResponse<Booking>>(
        api.get('/bookings', { params: { status: statusFilter || undefined, page, size: 15 } })
      ),
  });
  const { data: customers } = useQuery({
    queryKey: ['customers-select'],
    queryFn: () => unwrap<PageResponse<Customer>>(api.get('/customers', { params: { size: 100 } })),
  });
  const { data: services } = useQuery({
    queryKey: ['services-select'],
    queryFn: () => unwrap<ServiceItem[]>(api.get('/services', { params: { availableOnly: true } })),
  });
  const { data: techs } = useQuery({
    queryKey: ['techs-select'],
    queryFn: () => unwrap<PageResponse<Technician>>(api.get('/technicians', { params: { size: 50 } })),
  });

  const createMut = useMutation({
    mutationFn: () => api.post('/bookings', form),
    onSuccess: () => {
      qc.invalidateQueries({ queryKey: ['bookings'] });
      toast.success('Booking created.');
      setCreateOpen(false);
    },
    onError: (err) => toast.error(getApiError(err)),
  });

  const statusMut = useMutation({
    mutationFn: ({ id, status }: { id: string; status: string }) => api.patch(`/bookings/${id}/status`, { status }),
    onSuccess: () => {
      qc.invalidateQueries({ queryKey: ['bookings'] });
      toast.success('Booking status updated.');
    },
    onError: (err) => toast.error(getApiError(err)),
  });

  const convertMut = useMutation({
    mutationFn: () =>
      api.post(`/bookings/${convertTarget?.id}/convert-to-job`, {
        technicianId: convertTechId || null,
        priority: convertPriority,
      }),
    onSuccess: () => {
      qc.invalidateQueries({ queryKey: ['bookings'] });
      qc.invalidateQueries({ queryKey: ['jobs'] });
      toast.success('Booking converted into a service job!');
      setConvertTarget(null);
      setConvertTechId('');
    },
    onError: (err) => toast.error(getApiError(err)),
  });

  return (
    <div className="space-y-4">
      <PageHeader
        title="Bookings"
        subtitle="Manage incoming customer service requests and convert them into field jobs"
        actions={<Button onClick={() => setCreateOpen(true)}><Plus className="w-4 h-4" /> New Booking</Button>}
      />

      <Card className="p-3 flex flex-wrap gap-2">
        {['', 'PENDING', 'CONFIRMED', 'ASSIGNED', 'IN_PROGRESS', 'COMPLETED', 'CANCELLED'].map((st) => (
          <button
            key={st || 'ALL'}
            onClick={() => { setStatusFilter(st); setPage(0); }}
            className={`px-3 py-1.5 rounded-lg text-xs font-medium transition-colors ${
              statusFilter === st ? 'bg-brand-600 text-white' : 'bg-slate-100 text-slate-600 hover:bg-slate-200'
            }`}
          >
            {st ? st.replace('_', ' ') : 'All'}
          </button>
        ))}
      </Card>

      <Card className="overflow-hidden">
        {isLoading ? <LoadingState /> : !data || data.content.length === 0 ? (
          <EmptyState title="No bookings found" description="Create a booking or wait for customers to book from the portal." />
        ) : (
          <>
            <div className="overflow-x-auto">
              <table className="w-full text-sm">
                <thead className="bg-slate-50 text-xs text-slate-500 text-left">
                  <tr>
                    <th className="px-4 py-3 font-medium">Reference</th>
                    <th className="px-4 py-3 font-medium">Customer</th>
                    <th className="px-4 py-3 font-medium">Service</th>
                    <th className="px-4 py-3 font-medium">Date & Slot (IST)</th>
                    <th className="px-4 py-3 font-medium">Est. Cost</th>
                    <th className="px-4 py-3 font-medium">Status</th>
                    <th className="px-4 py-3 font-medium text-right">Actions</th>
                  </tr>
                </thead>
                <tbody className="divide-y divide-slate-100">
                  {data.content.map((b) => (
                    <tr key={b.id} className="hover:bg-slate-50">
                      <td className="px-4 py-3 font-semibold text-slate-900">{b.bookingRef}</td>
                      <td className="px-4 py-3 text-xs">
                        <div className="font-medium text-slate-800">{b.customerName}</div>
                        <div className="text-slate-400">{b.city} · {b.pinCode}</div>
                      </td>
                      <td className="px-4 py-3 text-xs text-slate-700">{b.serviceName}</td>
                      <td className="px-4 py-3 text-xs text-slate-600 whitespace-nowrap">
                        <div className="inline-flex items-center gap-1"><Calendar className="w-3.5 h-3.5 text-slate-400" /> {formatDateIST(b.scheduledDate)}</div>
                        <div className="text-slate-400">{b.preferredTimeSlot}</div>
                      </td>
                      <td className="px-4 py-3 text-xs font-medium tabular-nums">{formatINR(b.estimatedAmount)}</td>
                      <td className="px-4 py-3"><StatusBadge status={b.status} /></td>
                      <td className="px-4 py-3 text-right">
                        <div className="inline-flex items-center gap-1">
                          {b.status === 'PENDING' && (
                            <>
                              <button onClick={() => statusMut.mutate({ id: b.id, status: 'CONFIRMED' })} className="p-1.5 text-emerald-600 hover:bg-emerald-50 rounded" title="Confirm"><Check className="w-4 h-4" /></button>
                              <button onClick={() => statusMut.mutate({ id: b.id, status: 'REJECTED' })} className="p-1.5 text-red-600 hover:bg-red-50 rounded" title="Reject"><X className="w-4 h-4" /></button>
                            </>
                          )}
                          {['PENDING', 'CONFIRMED'].includes(b.status) && (
                            <Button size="sm" variant="secondary" onClick={() => setConvertTarget(b)}>
                              <ArrowRightCircle className="w-3.5 h-3.5" /> Convert to Job
                            </Button>
                          )}
                        </div>
                      </td>
                    </tr>
                  ))}
                </tbody>
              </table>
            </div>
            <Pagination page={data.page} totalPages={data.totalPages} totalElements={data.totalElements} onChange={setPage} />
          </>
        )}
      </Card>

      <Modal open={createOpen} onClose={() => setCreateOpen(false)} title="Create Service Booking" size="md">
        <form onSubmit={(e) => { e.preventDefault(); createMut.mutate(); }} className="space-y-3.5">
          <Field label="Customer" required>
            <select required value={form.customerId} onChange={(e) => setForm({ ...form, customerId: e.target.value })} className={inputClass}>
              <option value="">Select customer...</option>
              {(customers?.content ?? []).map((c) => <option key={c.id} value={c.id}>{c.fullName} ({c.pinCode})</option>)}
            </select>
          </Field>
          <Field label="Service" required>
            <select required value={form.serviceId} onChange={(e) => setForm({ ...form, serviceId: e.target.value })} className={inputClass}>
              <option value="">Select service...</option>
              {(services ?? []).map((s) => <option key={s.id} value={s.id}>{s.name} — {formatINR(s.basePriceInr)}</option>)}
            </select>
          </Field>
          <div className="grid grid-cols-2 gap-3">
            <Field label="Date (IST)" required><input type="date" required value={form.scheduledDate} onChange={(e) => setForm({ ...form, scheduledDate: e.target.value })} className={inputClass} /></Field>
            <Field label="Time Slot" required>
              <select value={form.preferredTimeSlot} onChange={(e) => setForm({ ...form, preferredTimeSlot: e.target.value })} className={inputClass}>
                <option>09:00 - 10:00</option><option>10:00 - 11:00</option><option>11:00 - 12:00</option>
                <option>13:00 - 14:00</option><option>15:00 - 16:00</option><option>17:00 - 18:00</option>
              </select>
            </Field>
          </div>
          <Field label="Problem Description">
            <textarea rows={3} value={form.problemDescription} onChange={(e) => setForm({ ...form, problemDescription: e.target.value })} className={inputClass} placeholder="Describe the issue reported by the customer..." />
          </Field>
          <div className="flex justify-end gap-2 pt-2">
            <Button type="button" variant="secondary" onClick={() => setCreateOpen(false)}>Cancel</Button>
            <Button type="submit" loading={createMut.isPending}>Submit Booking</Button>
          </div>
        </form>
      </Modal>

      <Modal open={Boolean(convertTarget)} onClose={() => setConvertTarget(null)} title={`Convert ${convertTarget?.bookingRef} to Job`} size="sm">
        <div className="space-y-3.5">
          <Field label="Assign Technician (Optional)">
            <select value={convertTechId} onChange={(e) => setConvertTechId(e.target.value)} className={inputClass}>
              <option value="">Leave Unassigned (send to Dispatch)</option>
              {(techs?.content ?? []).map((t) => <option key={t.id} value={t.id}>{t.fullName} ({t.availabilityStatus})</option>)}
            </select>
          </Field>
          <Field label="Priority">
            <select value={convertPriority} onChange={(e) => setConvertPriority(e.target.value)} className={inputClass}>
              <option value="LOW">Low</option><option value="MEDIUM">Medium</option>
              <option value="HIGH">High</option><option value="URGENT">Urgent</option>
            </select>
          </Field>
          <div className="flex justify-end gap-2 pt-2">
            <Button variant="secondary" onClick={() => setConvertTarget(null)}>Cancel</Button>
            <Button loading={convertMut.isPending} onClick={() => convertMut.mutate()}>Create Job</Button>
          </div>
        </div>
      </Modal>
    </div>
  );
};
