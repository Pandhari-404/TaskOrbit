import React, { useState } from 'react';
import { useMutation, useQuery, useQueryClient } from '@tanstack/react-query';
import { Plus, Trash2, Tag } from 'lucide-react';
import { api, getApiError, unwrap } from '../../api/client';
import { ServiceCategory, ServiceItem } from '../../types';
import { useToast } from '../../context/ToastContext';
import { formatINR } from '../../lib/format';
import { Button, Card, EmptyState, Field, inputClass, LoadingState, Modal, PageHeader, StatusBadge } from '../../components/ui';

export const ServicesPage: React.FC = () => {
  const qc = useQueryClient();
  const toast = useToast();
  const [svcModal, setSvcModal] = useState(false);
  const [catModal, setCatModal] = useState(false);
  const [catForm, setCatForm] = useState({ name: '', description: '' });
  const [svcForm, setSvcForm] = useState({
    categoryId: '', name: '', code: '', description: '', basePriceInr: '499',
    estimatedDurationMin: '60', sacHsnCode: '998719', gstApplicable: true, gstRate: '18', taxMode: 'TAX_EXCLUSIVE',
  });

  const { data: categories } = useQuery({
    queryKey: ['service-categories'],
    queryFn: () => unwrap<ServiceCategory[]>(api.get('/services/categories')),
  });
  const { data: services, isLoading } = useQuery({
    queryKey: ['services'],
    queryFn: () => unwrap<ServiceItem[]>(api.get('/services')),
  });

  const createCatMut = useMutation({
    mutationFn: () => api.post('/services/categories', catForm),
    onSuccess: () => {
      qc.invalidateQueries({ queryKey: ['service-categories'] });
      toast.success('Category added.');
      setCatModal(false);
      setCatForm({ name: '', description: '' });
    },
    onError: (err) => toast.error(getApiError(err)),
  });

  const createSvcMut = useMutation({
    mutationFn: () =>
      api.post('/services', {
        ...svcForm,
        categoryId: svcForm.categoryId || null,
        basePriceInr: Number(svcForm.basePriceInr),
        estimatedDurationMin: Number(svcForm.estimatedDurationMin),
        gstRate: Number(svcForm.gstRate),
      }),
    onSuccess: () => {
      qc.invalidateQueries({ queryKey: ['services'] });
      toast.success('Service added to catalog.');
      setSvcModal(false);
    },
    onError: (err) => toast.error(getApiError(err)),
  });

  const deleteSvcMut = useMutation({
    mutationFn: (id: string) => api.delete(`/services/${id}`),
    onSuccess: () => {
      qc.invalidateQueries({ queryKey: ['services'] });
      toast.success('Service removed.');
    },
  });

  return (
    <div className="space-y-4">
      <PageHeader
        title="Service Catalog"
        subtitle="Configure services, duration, pricing, SAC/HSN codes, and GST tax rules"
        actions={
          <>
            <Button variant="secondary" onClick={() => setCatModal(true)}><Tag className="w-4 h-4" /> Add Category</Button>
            <Button onClick={() => setSvcModal(true)}><Plus className="w-4 h-4" /> Add Service</Button>
          </>
        }
      />

      {categories && categories.length > 0 && (
        <div className="flex flex-wrap gap-2">
          {categories.map((c) => (
            <span key={c.id} className="px-3 py-1 rounded-full bg-white border border-slate-200 text-xs font-medium text-slate-700">
              {c.name}
            </span>
          ))}
        </div>
      )}

      <Card className="overflow-hidden">
        {isLoading ? <LoadingState /> : !services || services.length === 0 ? (
          <EmptyState title="No services configured" description="Create categories and services to accept bookings." />
        ) : (
          <div className="overflow-x-auto">
            <table className="w-full text-sm">
              <thead className="bg-slate-50 text-xs text-slate-500 text-left">
                <tr>
                  <th className="px-4 py-3 font-medium">Service</th>
                  <th className="px-4 py-3 font-medium">Category</th>
                  <th className="px-4 py-3 font-medium">Price</th>
                  <th className="px-4 py-3 font-medium">Duration</th>
                  <th className="px-4 py-3 font-medium">GST Rule</th>
                  <th className="px-4 py-3 font-medium">Status</th>
                  <th className="px-4 py-3 font-medium text-right">Action</th>
                </tr>
              </thead>
              <tbody className="divide-y divide-slate-100">
                {services.map((s) => (
                  <tr key={s.id} className="hover:bg-slate-50">
                    <td className="px-4 py-3">
                      <div className="font-medium text-slate-900">{s.name}</div>
                      <div className="text-[11px] text-slate-400">{s.code ? `${s.code} · ` : ''}{s.sacHsnCode ? `SAC ${s.sacHsnCode}` : ''}</div>
                    </td>
                    <td className="px-4 py-3 text-xs text-slate-600">{s.categoryName || 'General'}</td>
                    <td className="px-4 py-3 font-medium text-slate-900 tabular-nums">{formatINR(s.basePriceInr)}</td>
                    <td className="px-4 py-3 text-xs text-slate-600">{s.estimatedDurationMin} min</td>
                    <td className="px-4 py-3 text-xs text-slate-600">
                      {s.gstApplicable && s.taxMode !== 'EXEMPT' ? `${s.gstRate}% (${s.taxMode === 'TAX_INCLUSIVE' ? 'Incl.' : 'Excl.'})` : 'Exempt'}
                    </td>
                    <td className="px-4 py-3"><StatusBadge status={s.available ? 'ACTIVE' : 'INACTIVE'} /></td>
                    <td className="px-4 py-3 text-right">
                      <button onClick={() => deleteSvcMut.mutate(s.id)} className="p-1.5 text-slate-400 hover:text-red-600 rounded"><Trash2 className="w-4 h-4" /></button>
                    </td>
                  </tr>
                ))}
              </tbody>
            </table>
          </div>
        )}
      </Card>

      <Modal open={catModal} onClose={() => setCatModal(false)} title="Add Service Category" size="sm">
        <form onSubmit={(e) => { e.preventDefault(); createCatMut.mutate(); }} className="space-y-3.5">
          <Field label="Category Name" required><input required value={catForm.name} onChange={(e) => setCatForm({ ...catForm, name: e.target.value })} className={inputClass} placeholder="Solar Maintenance" /></Field>
          <Field label="Description"><input value={catForm.description} onChange={(e) => setCatForm({ ...catForm, description: e.target.value })} className={inputClass} /></Field>
          <div className="flex justify-end gap-2"><Button type="button" variant="secondary" onClick={() => setCatModal(false)}>Cancel</Button><Button type="submit" loading={createCatMut.isPending}>Save</Button></div>
        </form>
      </Modal>

      <Modal open={svcModal} onClose={() => setSvcModal(false)} title="Add Service" size="lg">
        <form onSubmit={(e) => { e.preventDefault(); createSvcMut.mutate(); }} className="grid sm:grid-cols-2 gap-3.5">
          <Field label="Service Name" required><input required value={svcForm.name} onChange={(e) => setSvcForm({ ...svcForm, name: e.target.value })} className={inputClass} /></Field>
          <Field label="Category">
            <select value={svcForm.categoryId} onChange={(e) => setSvcForm({ ...svcForm, categoryId: e.target.value })} className={inputClass}>
              <option value="">General</option>
              {(categories ?? []).map((c) => <option key={c.id} value={c.id}>{c.name}</option>)}
            </select>
          </Field>
          <Field label="Base Price (INR)" required><input type="number" step="0.01" required value={svcForm.basePriceInr} onChange={(e) => setSvcForm({ ...svcForm, basePriceInr: e.target.value })} className={inputClass} /></Field>
          <Field label="Duration (Minutes)" required><input type="number" required value={svcForm.estimatedDurationMin} onChange={(e) => setSvcForm({ ...svcForm, estimatedDurationMin: e.target.value })} className={inputClass} /></Field>
          <Field label="Service Code"><input value={svcForm.code} onChange={(e) => setSvcForm({ ...svcForm, code: e.target.value })} className={inputClass} placeholder="AC-REP" /></Field>
          <Field label="SAC / HSN Code"><input value={svcForm.sacHsnCode} onChange={(e) => setSvcForm({ ...svcForm, sacHsnCode: e.target.value })} className={inputClass} placeholder="998719" /></Field>
          <Field label="GST Rate (%)"><input type="number" step="0.5" value={svcForm.gstRate} onChange={(e) => setSvcForm({ ...svcForm, gstRate: e.target.value })} className={inputClass} /></Field>
          <Field label="Tax Mode">
            <select value={svcForm.taxMode} onChange={(e) => setSvcForm({ ...svcForm, taxMode: e.target.value })} className={inputClass}>
              <option value="TAX_EXCLUSIVE">Tax Exclusive</option>
              <option value="TAX_INCLUSIVE">Tax Inclusive</option>
              <option value="EXEMPT">Tax Exempt / Non-taxable</option>
            </select>
          </Field>
          <div className="sm:col-span-2">
            <Field label="Description"><textarea rows={2} value={svcForm.description} onChange={(e) => setSvcForm({ ...svcForm, description: e.target.value })} className={inputClass} /></Field>
          </div>
          <div className="sm:col-span-2 flex justify-end gap-2 pt-2">
            <Button type="button" variant="secondary" onClick={() => setSvcModal(false)}>Cancel</Button>
            <Button type="submit" loading={createSvcMut.isPending}>Add Service</Button>
          </div>
        </form>
      </Modal>
    </div>
  );
};
