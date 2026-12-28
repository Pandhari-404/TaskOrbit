import React, { useState } from 'react';
import { useMutation, useQuery, useQueryClient } from '@tanstack/react-query';
import { Plus, Search, Eye, Pencil, Trash2 } from 'lucide-react';
import { api, getApiError, unwrap } from '../../api/client';
import { Customer, PageResponse } from '../../types';
import { useToast } from '../../context/ToastContext';
import { formatDateIST, formatINR, INDIAN_STATES } from '../../lib/format';
import {
  Button, Card, ConfirmDialog, EmptyState, Field, inputClass, LoadingState,
  Modal, PageHeader, Pagination, StatusBadge,
} from '../../components/ui';

const emptyForm = {
  fullName: '', phone: '', email: '', gstin: '', customerType: 'INDIVIDUAL',
  addressLine: '', landmark: '', locality: '', city: 'Parbhani', district: '',
  state: 'Maharashtra', pinCode: '431401', whatsappOptIn: true, notes: '',
};

export const CustomersPage: React.FC = () => {
  const qc = useQueryClient();
  const toast = useToast();
  const [q, setQ] = useState('');
  const [typeFilter, setTypeFilter] = useState('');
  const [page, setPage] = useState(0);
  const [modalOpen, setModalOpen] = useState(false);
  const [editing, setEditing] = useState<Customer | null>(null);
  const [form, setForm] = useState<typeof emptyForm>(emptyForm);
  const [detailId, setDetailId] = useState<string | null>(null);
  const [deleteTarget, setDeleteTarget] = useState<Customer | null>(null);

  const { data, isLoading } = useQuery({
    queryKey: ['customers', q, typeFilter, page],
    queryFn: () =>
      unwrap<PageResponse<Customer>>(
        api.get('/customers', { params: { q: q || undefined, type: typeFilter || undefined, page, size: 15 } })
      ),
  });

  const { data: detailData } = useQuery({
    queryKey: ['customer-detail', detailId],
    queryFn: () => unwrap<Record<string, unknown>>(api.get(`/customers/${detailId}/details`)),
    enabled: Boolean(detailId),
  });

  const saveMut = useMutation({
    mutationFn: async () => {
      if (editing) return unwrap(api.put(`/customers/${editing.id}`, form));
      return unwrap(api.post('/customers', form));
    },
    onSuccess: () => {
      qc.invalidateQueries({ queryKey: ['customers'] });
      toast.success(editing ? 'Customer updated.' : 'Customer added.');
      setModalOpen(false);
      setEditing(null);
      setForm(emptyForm);
    },
    onError: (err) => toast.error(getApiError(err)),
  });

  const deleteMut = useMutation({
    mutationFn: (id: string) => api.delete(`/customers/${id}`),
    onSuccess: () => {
      qc.invalidateQueries({ queryKey: ['customers'] });
      toast.success('Customer deactivated.');
      setDeleteTarget(null);
    },
    onError: (err) => toast.error(getApiError(err)),
  });

  const openCreate = () => {
    setEditing(null);
    setForm(emptyForm);
    setModalOpen(true);
  };

  const openEdit = (c: Customer) => {
    setEditing(c);
    setForm({
      fullName: c.fullName, phone: c.phone, email: c.email || '', gstin: c.gstin || '',
      customerType: c.customerType, addressLine: c.addressLine, landmark: c.landmark || '',
      locality: c.locality || '', city: c.city, district: c.district || '', state: c.state,
      pinCode: c.pinCode, whatsappOptIn: c.whatsappOptIn, notes: c.notes || '',
    });
    setModalOpen(true);
  };

  const detail = detailData as {
    customer?: Customer;
    bookingCount?: number;
    jobs?: { id: string; jobCode: string; serviceName: string; scheduledDate: string; status: string; amount: number }[];
    invoices?: { id: string; invoiceNumber: string; invoiceDate: string; totalAmount: number; balanceAmount: number; status: string }[];
  } | undefined;

  return (
    <div className="space-y-4">
      <PageHeader
        title="Customers"
        subtitle="Manage individual and business customers with complete service history"
        actions={<Button onClick={openCreate}><Plus className="w-4 h-4" /> Add Customer</Button>}
      />

      <Card className="p-3.5 flex flex-col sm:flex-row gap-3">
        <div className="relative flex-1">
          <Search className="w-4 h-4 text-slate-400 absolute left-3 top-2.5" />
          <input
            value={q}
            onChange={(e) => { setQ(e.target.value); setPage(0); }}
            placeholder="Search by name, phone, email, city, or PIN code..."
            className={`${inputClass} pl-9`}
          />
        </div>
        <select value={typeFilter} onChange={(e) => { setTypeFilter(e.target.value); setPage(0); }} className={`${inputClass} sm:w-44`}>
          <option value="">All Types</option>
          <option value="INDIVIDUAL">Individual</option>
          <option value="BUSINESS">Business</option>
        </select>
      </Card>

      <Card className="overflow-hidden">
        {isLoading ? (
          <LoadingState />
        ) : !data || data.content.length === 0 ? (
          <EmptyState title="No customers found" description="Add your first customer to start scheduling bookings and GST invoices." action={<Button onClick={openCreate}><Plus className="w-4 h-4" /> Add Customer</Button>} />
        ) : (
          <>
            <div className="overflow-x-auto">
              <table className="w-full text-sm">
                <thead className="bg-slate-50 text-xs text-slate-500 text-left">
                  <tr>
                    <th className="px-4 py-3 font-medium">Customer</th>
                    <th className="px-4 py-3 font-medium">Contact</th>
                    <th className="px-4 py-3 font-medium">Type</th>
                    <th className="px-4 py-3 font-medium">Location</th>
                    <th className="px-4 py-3 font-medium">Status</th>
                    <th className="px-4 py-3 font-medium text-right">Actions</th>
                  </tr>
                </thead>
                <tbody className="divide-y divide-slate-100">
                  {data.content.map((c) => (
                    <tr key={c.id} className="hover:bg-slate-50">
                      <td className="px-4 py-3">
                        <div className="font-medium text-slate-900">{c.fullName}</div>
                        {c.gstin && <div className="text-[11px] text-slate-400">GSTIN: {c.gstin}</div>}
                      </td>
                      <td className="px-4 py-3 text-xs text-slate-600">
                        <div>{c.phone}</div>
                        {c.email && <div className="text-slate-400">{c.email}</div>}
                      </td>
                      <td className="px-4 py-3"><StatusBadge status={c.customerType} label={c.customerType === 'BUSINESS' ? 'Business' : 'Individual'} /></td>
                      <td className="px-4 py-3 text-xs text-slate-600">{c.city}, {c.state} · {c.pinCode}</td>
                      <td className="px-4 py-3"><StatusBadge status={c.active ? 'ACTIVE' : 'INACTIVE'} /></td>
                      <td className="px-4 py-3 text-right">
                        <div className="inline-flex items-center gap-1">
                          <button onClick={() => setDetailId(c.id)} className="p-1.5 text-slate-500 hover:text-brand-600 rounded hover:bg-slate-100" title="View history"><Eye className="w-4 h-4" /></button>
                          <button onClick={() => openEdit(c)} className="p-1.5 text-slate-500 hover:text-brand-600 rounded hover:bg-slate-100" title="Edit"><Pencil className="w-4 h-4" /></button>
                          <button onClick={() => setDeleteTarget(c)} className="p-1.5 text-slate-500 hover:text-red-600 rounded hover:bg-red-50" title="Deactivate"><Trash2 className="w-4 h-4" /></button>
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

      {/* Add / Edit Modal */}
      <Modal open={modalOpen} onClose={() => setModalOpen(false)} title={editing ? 'Edit Customer' : 'Add Customer'} size="lg">
        <form onSubmit={(e) => { e.preventDefault(); saveMut.mutate(); }} className="grid sm:grid-cols-2 gap-3.5">
          <Field label="Full Name / Business Name" required>
            <input required value={form.fullName} onChange={(e) => setForm({ ...form, fullName: e.target.value })} className={inputClass} />
          </Field>
          <Field label="Customer Type">
            <select value={form.customerType} onChange={(e) => setForm({ ...form, customerType: e.target.value })} className={inputClass}>
              <option value="INDIVIDUAL">Individual</option>
              <option value="BUSINESS">Business</option>
            </select>
          </Field>
          <Field label="Mobile Number" required>
            <input required value={form.phone} onChange={(e) => setForm({ ...form, phone: e.target.value })} className={inputClass} />
          </Field>
          <Field label="Email">
            <input type="email" value={form.email} onChange={(e) => setForm({ ...form, email: e.target.value })} className={inputClass} />
          </Field>
          <Field label="GSTIN (Optional)">
            <input value={form.gstin} onChange={(e) => setForm({ ...form, gstin: e.target.value })} className={inputClass} placeholder="27AAACH7409R1ZZ" />
          </Field>
          <Field label="PIN Code" required>
            <input required maxLength={6} value={form.pinCode} onChange={(e) => setForm({ ...form, pinCode: e.target.value })} className={inputClass} />
          </Field>
          <div className="sm:col-span-2">
            <Field label="Address" required>
              <input required value={form.addressLine} onChange={(e) => setForm({ ...form, addressLine: e.target.value })} className={inputClass} />
            </Field>
          </div>
          <Field label="City" required>
            <input required value={form.city} onChange={(e) => setForm({ ...form, city: e.target.value })} className={inputClass} />
          </Field>
          <Field label="State" required>
            <select value={form.state} onChange={(e) => setForm({ ...form, state: e.target.value })} className={inputClass}>
              {INDIAN_STATES.map((s) => <option key={s} value={s}>{s}</option>)}
            </select>
          </Field>
          <div className="sm:col-span-2 flex items-center gap-2 text-xs text-slate-700">
            <input type="checkbox" id="waOptIn" checked={form.whatsappOptIn} onChange={(e) => setForm({ ...form, whatsappOptIn: e.target.checked })} />
            <label htmlFor="waOptIn">Customer opted in to WhatsApp Business notifications</label>
          </div>
          <div className="sm:col-span-2 flex justify-end gap-2 pt-2">
            <Button type="button" variant="secondary" onClick={() => setModalOpen(false)}>Cancel</Button>
            <Button type="submit" loading={saveMut.isPending}>{editing ? 'Save Changes' : 'Add Customer'}</Button>
          </div>
        </form>
      </Modal>

      {/* Customer Detail Modal */}
      <Modal open={Boolean(detailId)} onClose={() => setDetailId(null)} title={detail?.customer?.fullName ?? 'Customer Details'} size="xl">
        {!detail ? <LoadingState /> : (
          <div className="space-y-5 text-xs">
            <div className="grid sm:grid-cols-3 gap-3 bg-slate-50 rounded-lg p-3.5">
              <div><span className="text-slate-400">Phone</span><div className="font-medium text-slate-800">{detail.customer?.phone}</div></div>
              <div><span className="text-slate-400">Address</span><div className="font-medium text-slate-800">{detail.customer?.addressLine}, {detail.customer?.city} - {detail.customer?.pinCode}</div></div>
              <div><span className="text-slate-400">Bookings</span><div className="font-medium text-slate-800">{detail.bookingCount ?? 0} total</div></div>
            </div>
            <div>
              <h3 className="font-semibold text-slate-900 mb-2">Service Job History</h3>
              {(detail.jobs ?? []).length === 0 ? <p className="text-slate-400">No jobs yet.</p> : (
                <div className="border rounded-lg divide-y">
                  {(detail.jobs ?? []).map((j) => (
                    <div key={j.id} className="flex items-center justify-between px-3 py-2">
                      <div><span className="font-medium">{j.jobCode}</span> · {j.serviceName} ({formatDateIST(j.scheduledDate)})</div>
                      <div className="flex items-center gap-2"><span className="font-medium tabular-nums">{formatINR(j.amount)}</span><StatusBadge status={j.status} /></div>
                    </div>
                  ))}
                </div>
              )}
            </div>
            <div>
              <h3 className="font-semibold text-slate-900 mb-2">Invoices</h3>
              {(detail.invoices ?? []).length === 0 ? <p className="text-slate-400">No invoices yet.</p> : (
                <div className="border rounded-lg divide-y">
                  {(detail.invoices ?? []).map((inv) => (
                    <div key={inv.id} className="flex items-center justify-between px-3 py-2">
                      <div><span className="font-medium">{inv.invoiceNumber}</span> ({formatDateIST(inv.invoiceDate)})</div>
                      <div className="flex items-center gap-2"><span className="tabular-nums">{formatINR(inv.totalAmount)} (Due {formatINR(inv.balanceAmount)})</span><StatusBadge status={inv.status} /></div>
                    </div>
                  ))}
                </div>
              )}
            </div>
          </div>
        )}
      </Modal>

      <ConfirmDialog
        open={Boolean(deleteTarget)}
        title="Deactivate customer?"
        message={`This will deactivate ${deleteTarget?.fullName} while keeping historical invoices and job records intact.`}
        confirmLabel="Deactivate"
        danger
        loading={deleteMut.isPending}
        onConfirm={() => deleteTarget && deleteMut.mutate(deleteTarget.id)}
        onCancel={() => setDeleteTarget(null)}
      />
    </div>
  );
};
