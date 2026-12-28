import React, { useState } from 'react';
import { useNavigate } from 'react-router-dom';
import { useMutation, useQuery, useQueryClient } from '@tanstack/react-query';
import { Plus, Eye, FileText, Package, MessageSquare } from 'lucide-react';
import { api, getApiError, unwrap } from '../../api/client';
import { Customer, InventoryItem, Job, JobDetail, PageResponse, ServiceItem, Technician } from '../../types';
import { useToast } from '../../context/ToastContext';
import { formatDateIST, formatDateTimeIST, formatINR, todayISO } from '../../lib/format';
import {
  Button, Card, EmptyState, Field, inputClass, LoadingState, Modal, PageHeader, Pagination, StatusBadge,
} from '../../components/ui';

export const JobsPage: React.FC = () => {
  const qc = useQueryClient();
  const toast = useToast();
  const navigate = useNavigate();
  const [statusFilter, setStatusFilter] = useState('');
  const [page, setPage] = useState(0);
  const [createOpen, setCreateOpen] = useState(false);
  const [selectedJobId, setSelectedJobId] = useState<string | null>(null);
  const [noteText, setNoteText] = useState('');
  const [assignTechId, setAssignTechId] = useState('');
  const [matItemId, setMatItemId] = useState('');
  const [matQty, setMatQty] = useState('1');
  const [form, setForm] = useState({
    customerId: '', serviceId: '', technicianId: '', scheduledDate: todayISO(),
    scheduledTime: '10:00', priority: 'MEDIUM', problemDescription: '',
  });

  const { data, isLoading } = useQuery({
    queryKey: ['jobs', statusFilter, page],
    queryFn: () =>
      unwrap<PageResponse<Job>>(
        api.get('/jobs', { params: { status: statusFilter || undefined, page, size: 15 } })
      ),
  });
  const { data: detail } = useQuery({
    queryKey: ['job-detail', selectedJobId],
    queryFn: () => unwrap<JobDetail>(api.get(`/jobs/${selectedJobId}`)),
    enabled: Boolean(selectedJobId),
  });
  const { data: customers } = useQuery({ queryKey: ['customers-select'], queryFn: () => unwrap<PageResponse<Customer>>(api.get('/customers', { params: { size: 100 } })) });
  const { data: services } = useQuery({ queryKey: ['services-select'], queryFn: () => unwrap<ServiceItem[]>(api.get('/services')) });
  const { data: techs } = useQuery({ queryKey: ['techs-select'], queryFn: () => unwrap<PageResponse<Technician>>(api.get('/technicians', { params: { size: 50 } })) });
  const { data: invItems } = useQuery({ queryKey: ['inventory-items'], queryFn: () => unwrap<InventoryItem[]>(api.get('/inventory/items')) });

  const createMut = useMutation({
    mutationFn: () => api.post('/jobs', { ...form, technicianId: form.technicianId || null }),
    onSuccess: () => {
      qc.invalidateQueries({ queryKey: ['jobs'] });
      toast.success('Service job created.');
      setCreateOpen(false);
    },
    onError: (err) => toast.error(getApiError(err)),
  });

  const statusMut = useMutation({
    mutationFn: ({ id, status }: { id: string; status: string }) => api.patch(`/jobs/${id}/status`, { status }),
    onSuccess: () => {
      qc.invalidateQueries({ queryKey: ['jobs'] });
      qc.invalidateQueries({ queryKey: ['job-detail', selectedJobId] });
      toast.success('Job status updated.');
    },
    onError: (err) => toast.error(getApiError(err)),
  });

  const assignMut = useMutation({
    mutationFn: () => api.post(`/jobs/${selectedJobId}/assign`, { technicianId: assignTechId }),
    onSuccess: () => {
      qc.invalidateQueries({ queryKey: ['jobs'] });
      qc.invalidateQueries({ queryKey: ['job-detail', selectedJobId] });
      toast.success('Technician assigned.');
      setAssignTechId('');
    },
    onError: (err) => toast.error(getApiError(err)),
  });

  const noteMut = useMutation({
    mutationFn: () => api.post(`/jobs/${selectedJobId}/notes`, { noteType: 'WORK', content: noteText }),
    onSuccess: () => {
      qc.invalidateQueries({ queryKey: ['job-detail', selectedJobId] });
      setNoteText('');
      toast.success('Work note added.');
    },
    onError: (err) => toast.error(getApiError(err)),
  });

  const matMut = useMutation({
    mutationFn: () => api.post(`/jobs/${selectedJobId}/materials`, { itemId: matItemId, quantity: Number(matQty) }),
    onSuccess: () => {
      qc.invalidateQueries({ queryKey: ['job-detail', selectedJobId] });
      qc.invalidateQueries({ queryKey: ['inventory-items'] });
      toast.success('Material recorded and stock deducted.');
      setMatItemId('');
      setMatQty('1');
    },
    onError: (err) => toast.error(getApiError(err)),
  });

  const genInvMut = useMutation({
    mutationFn: (jobId: string) => unwrap<{ id: string }>(api.post(`/invoices/from-job/${jobId}`)),
    onSuccess: () => {
      toast.success('GST Invoice generated from job!');
      navigate('/invoices');
    },
    onError: (err) => toast.error(getApiError(err)),
  });

  return (
    <div className="space-y-4">
      <PageHeader
        title="Service Jobs"
        subtitle="Track assignments, execution progress, materials used, and invoicing"
        actions={<Button onClick={() => setCreateOpen(true)}><Plus className="w-4 h-4" /> Create Job</Button>}
      />

      <Card className="p-3 flex flex-wrap gap-2">
        {['', 'OPEN', 'ASSIGNED', 'ACCEPTED', 'TRAVELLING', 'IN_PROGRESS', 'COMPLETED', 'CANCELLED'].map((st) => (
          <button
            key={st || 'ALL'}
            onClick={() => { setStatusFilter(st); setPage(0); }}
            className={`px-3 py-1.5 rounded-lg text-xs font-medium ${statusFilter === st ? 'bg-brand-600 text-white' : 'bg-slate-100 text-slate-600 hover:bg-slate-200'}`}
          >
            {st ? st.replace('_', ' ') : 'All'}
          </button>
        ))}
      </Card>

      <Card className="overflow-hidden">
        {isLoading ? <LoadingState /> : !data || data.content.length === 0 ? (
          <EmptyState title="No jobs found" description="Create a job or convert a booking to get started." />
        ) : (
          <>
            <div className="overflow-x-auto">
              <table className="w-full text-sm">
                <thead className="bg-slate-50 text-xs text-slate-500 text-left">
                  <tr>
                    <th className="px-4 py-3 font-medium">Job ID</th>
                    <th className="px-4 py-3 font-medium">Customer</th>
                    <th className="px-4 py-3 font-medium">Service</th>
                    <th className="px-4 py-3 font-medium">Technician</th>
                    <th className="px-4 py-3 font-medium">Schedule</th>
                    <th className="px-4 py-3 font-medium">Priority</th>
                    <th className="px-4 py-3 font-medium">Status</th>
                    <th className="px-4 py-3 font-medium text-right">Details</th>
                  </tr>
                </thead>
                <tbody className="divide-y divide-slate-100">
                  {data.content.map((j) => (
                    <tr key={j.id} className="hover:bg-slate-50">
                      <td className="px-4 py-3 font-semibold text-slate-900">{j.jobCode}</td>
                      <td className="px-4 py-3 text-xs">
                        <div className="font-medium text-slate-800">{j.customerName}</div>
                        <div className="text-slate-400">{j.city} · {j.pinCode}</div>
                      </td>
                      <td className="px-4 py-3 text-xs text-slate-700">{j.serviceName}</td>
                      <td className="px-4 py-3 text-xs text-slate-700">{j.technicianName ?? <span className="text-amber-600 font-medium">Unassigned</span>}</td>
                      <td className="px-4 py-3 text-xs text-slate-600 whitespace-nowrap">{formatDateIST(j.scheduledDate)} · {j.scheduledTime}</td>
                      <td className="px-4 py-3"><StatusBadge status={j.priority} /></td>
                      <td className="px-4 py-3"><StatusBadge status={j.status} /></td>
                      <td className="px-4 py-3 text-right">
                        <Button size="sm" variant="ghost" onClick={() => setSelectedJobId(j.id)}><Eye className="w-4 h-4" /> Open</Button>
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

      {/* Job Detail Modal */}
      <Modal open={Boolean(selectedJobId)} onClose={() => setSelectedJobId(null)} title={detail ? `${detail.job.jobCode} — ${detail.job.serviceName}` : 'Job Details'} size="xl">
        {!detail ? <LoadingState /> : (
          <div className="space-y-5 text-xs">
            <div className="grid sm:grid-cols-3 gap-3 bg-slate-50 rounded-lg p-4">
              <div><span className="text-slate-400">Customer</span><div className="font-semibold text-slate-900 mt-0.5">{detail.job.customerName}</div><div className="text-slate-500">{detail.job.customerPhone}</div></div>
              <div><span className="text-slate-400">Address</span><div className="font-medium text-slate-800 mt-0.5">{detail.job.serviceAddress}, {detail.job.city} - {detail.job.pinCode}</div></div>
              <div><span className="text-slate-400">Status & Estimate</span><div className="mt-1 flex items-center gap-2"><StatusBadge status={detail.job.status} /><span className="font-semibold tabular-nums">{formatINR(detail.job.finalCost ?? detail.job.estimatedCost)}</span></div></div>
            </div>

            <div className="flex flex-wrap items-center gap-2 justify-between border-y border-slate-100 py-3">
              <div className="flex flex-wrap items-center gap-2">
                <select value={assignTechId} onChange={(e) => setAssignTechId(e.target.value)} className="border rounded-lg px-2.5 py-1.5 text-xs">
                  <option value="">Reassign technician...</option>
                  {(techs?.content ?? []).map((t) => <option key={t.id} value={t.id}>{t.fullName} ({t.availabilityStatus})</option>)}
                </select>
                <Button size="sm" variant="secondary" disabled={!assignTechId} loading={assignMut.isPending} onClick={() => assignMut.mutate()}>Assign</Button>
                <select value={detail.job.status} onChange={(e) => statusMut.mutate({ id: detail.job.id, status: e.target.value })} className="border rounded-lg px-2.5 py-1.5 text-xs">
                  {['OPEN', 'ASSIGNED', 'ACCEPTED', 'TRAVELLING', 'ARRIVED', 'IN_PROGRESS', 'COMPLETED', 'CANCELLED'].map((st) => (
                    <option key={st} value={st}>{st.replace('_', ' ')}</option>
                  ))}
                </select>
              </div>
              <Button size="sm" loading={genInvMut.isPending} onClick={() => genInvMut.mutate(detail.job.id)}>
                <FileText className="w-3.5 h-3.5" /> Generate GST Invoice
              </Button>
            </div>

            <div className="grid md:grid-cols-2 gap-4">
              {/* Materials Used */}
              <div className="space-y-2.5">
                <h3 className="font-semibold text-slate-900 flex items-center gap-1.5"><Package className="w-4 h-4 text-brand-600" /> Materials Used (Auto-deducts stock)</h3>
                <div className="flex gap-2">
                  <select value={matItemId} onChange={(e) => setMatItemId(e.target.value)} className="flex-1 border rounded-lg px-2 py-1.5 text-xs">
                    <option value="">Select item...</option>
                    {(invItems ?? []).map((it) => <option key={it.id} value={it.id}>{it.name} ({it.availableQuantity} {it.unit})</option>)}
                  </select>
                  <input type="number" min="0.5" step="0.5" value={matQty} onChange={(e) => setMatQty(e.target.value)} className="w-16 border rounded-lg px-2 py-1.5 text-xs" />
                  <Button size="sm" variant="secondary" disabled={!matItemId} loading={matMut.isPending} onClick={() => matMut.mutate()}>Add</Button>
                </div>
                <div className="border rounded-lg divide-y">
                  {detail.materials.length === 0 ? <p className="p-3 text-slate-400">No materials recorded.</p> : detail.materials.map((m) => (
                    <div key={m.id} className="flex justify-between px-3 py-2">
                      <span>{m.itemName} × {m.quantity}</span>
                      <span className="font-medium tabular-nums">{formatINR(m.totalPrice)}</span>
                    </div>
                  ))}
                </div>
              </div>

              {/* Work Notes */}
              <div className="space-y-2.5">
                <h3 className="font-semibold text-slate-900 flex items-center gap-1.5"><MessageSquare className="w-4 h-4 text-brand-600" /> Work Notes</h3>
                <div className="flex gap-2">
                  <input value={noteText} onChange={(e) => setNoteText(e.target.value)} placeholder="Add observation or work note..." className="flex-1 border rounded-lg px-2.5 py-1.5 text-xs" />
                  <Button size="sm" variant="secondary" disabled={!noteText.trim()} loading={noteMut.isPending} onClick={() => noteMut.mutate()}>Post</Button>
                </div>
                <div className="border rounded-lg divide-y max-h-40 overflow-y-auto">
                  {detail.notes.length === 0 ? <p className="p-3 text-slate-400">No notes yet.</p> : detail.notes.map((n) => (
                    <div key={n.id} className="px-3 py-2">
                      <div className="font-medium text-slate-800">{n.authorName} <span className="font-normal text-slate-400">· {formatDateTimeIST(n.createdAt)}</span></div>
                      <p className="text-slate-600 mt-0.5">{n.content}</p>
                    </div>
                  ))}
                </div>
              </div>
            </div>

            {/* Status History */}
            <div>
              <h3 className="font-semibold text-slate-900 mb-2">Status Timeline</h3>
              <div className="border rounded-lg divide-y">
                {detail.history.map((h) => (
                  <div key={h.id} className="flex items-center justify-between px-3 py-2 gap-2">
                    <div className="flex items-center gap-2"><StatusBadge status={h.toStatus} /><span className="text-slate-600">{h.note || 'Status updated'}</span></div>
                    <span className="text-slate-400 whitespace-nowrap">{h.changedByName} · {formatDateTimeIST(h.createdAt)}</span>
                  </div>
                ))}
              </div>
            </div>
          </div>
        )}
      </Modal>

      {/* Create Job Modal */}
      <Modal open={createOpen} onClose={() => setCreateOpen(false)} title="Create Service Job" size="md">
        <form onSubmit={(e) => { e.preventDefault(); createMut.mutate(); }} className="space-y-3.5">
          <Field label="Customer" required>
            <select required value={form.customerId} onChange={(e) => setForm({ ...form, customerId: e.target.value })} className={inputClass}>
              <option value="">Select customer...</option>
              {(customers?.content ?? []).map((c) => <option key={c.id} value={c.id}>{c.fullName}</option>)}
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
            <Field label="Time (IST)" required><input type="time" required value={form.scheduledTime} onChange={(e) => setForm({ ...form, scheduledTime: e.target.value })} className={inputClass} /></Field>
          </div>
          <div className="grid grid-cols-2 gap-3">
            <Field label="Technician (Optional)">
              <select value={form.technicianId} onChange={(e) => setForm({ ...form, technicianId: e.target.value })} className={inputClass}>
                <option value="">Unassigned</option>
                {(techs?.content ?? []).map((t) => <option key={t.id} value={t.id}>{t.fullName}</option>)}
              </select>
            </Field>
            <Field label="Priority">
              <select value={form.priority} onChange={(e) => setForm({ ...form, priority: e.target.value })} className={inputClass}>
                <option value="LOW">Low</option><option value="MEDIUM">Medium</option><option value="HIGH">High</option><option value="URGENT">Urgent</option>
              </select>
            </Field>
          </div>
          <Field label="Problem Description"><textarea rows={2} value={form.problemDescription} onChange={(e) => setForm({ ...form, problemDescription: e.target.value })} className={inputClass} /></Field>
          <div className="flex justify-end gap-2 pt-2">
            <Button type="button" variant="secondary" onClick={() => setCreateOpen(false)}>Cancel</Button>
            <Button type="submit" loading={createMut.isPending}>Create Job</Button>
          </div>
        </form>
      </Modal>
    </div>
  );
};
