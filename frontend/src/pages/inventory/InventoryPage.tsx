import React, { useState } from 'react';
import { useMutation, useQuery, useQueryClient } from '@tanstack/react-query';
import { Plus, AlertTriangle, ArrowUpDown } from 'lucide-react';
import { api, getApiError, unwrap } from '../../api/client';
import { InventoryItem } from '../../types';
import { useToast } from '../../context/ToastContext';
import { formatDateTimeIST, formatINR } from '../../lib/format';
import { Button, Card, EmptyState, Field, inputClass, LoadingState, Modal, PageHeader, StatusBadge } from '../../components/ui';

interface InvTx {
  id: string;
  itemName: string;
  transactionType: string;
  quantityDelta: number;
  balanceAfter: number;
  referenceNote?: string;
  createdAt: string;
}

export const InventoryPage: React.FC = () => {
  const qc = useQueryClient();
  const toast = useToast();
  const [tab, setTab] = useState<'items' | 'history'>('items');
  const [itemModal, setItemModal] = useState(false);
  const [adjustTarget, setAdjustTarget] = useState<InventoryItem | null>(null);
  const [adjustForm, setAdjustForm] = useState({ transactionType: 'PURCHASE', quantityDelta: '10', referenceNote: '' });
  const [form, setForm] = useState({
    name: '', sku: '', category: 'HVAC', unit: 'PCS', availableQuantity: '10',
    minStockLevel: '5', purchasePrice: '100', sellingPrice: '200', gstRate: '18',
  });

  const { data: items, isLoading } = useQuery({
    queryKey: ['inventory-items'],
    queryFn: () => unwrap<InventoryItem[]>(api.get('/inventory/items')),
  });
  const { data: txs } = useQuery({
    queryKey: ['inventory-txs'],
    queryFn: () => unwrap<InvTx[]>(api.get('/inventory/transactions')),
    enabled: tab === 'history',
  });

  const createMut = useMutation({
    mutationFn: () =>
      api.post('/inventory/items', {
        ...form,
        availableQuantity: Number(form.availableQuantity),
        minStockLevel: Number(form.minStockLevel),
        purchasePrice: Number(form.purchasePrice),
        sellingPrice: Number(form.sellingPrice),
        gstRate: Number(form.gstRate),
      }),
    onSuccess: () => {
      qc.invalidateQueries({ queryKey: ['inventory-items'] });
      toast.success('Inventory item created.');
      setItemModal(false);
    },
    onError: (err) => toast.error(getApiError(err)),
  });

  const adjustMut = useMutation({
    mutationFn: () => {
      const sign = ['JOB_USAGE'].includes(adjustForm.transactionType) ? -1 : 1;
      const qty = Math.abs(Number(adjustForm.quantityDelta)) * sign;
      return api.post(`/inventory/items/${adjustTarget?.id}/adjust`, {
        transactionType: adjustForm.transactionType,
        quantityDelta: adjustForm.transactionType === 'ADJUSTMENT' ? Number(adjustForm.quantityDelta) : qty,
        referenceNote: adjustForm.referenceNote,
      });
    },
    onSuccess: () => {
      qc.invalidateQueries({ queryKey: ['inventory-items'] });
      qc.invalidateQueries({ queryKey: ['inventory-txs'] });
      toast.success('Stock level updated.');
      setAdjustTarget(null);
    },
    onError: (err) => toast.error(getApiError(err)),
  });

  const lowCount = (items ?? []).filter((i) => i.lowStock).length;

  return (
    <div className="space-y-4">
      <PageHeader
        title="Inventory Management"
        subtitle="Track spare parts, low-stock alerts, and transactional movement history"
        actions={<Button onClick={() => setItemModal(true)}><Plus className="w-4 h-4" /> Add Item</Button>}
      />

      {lowCount > 0 && (
        <div className="flex items-center gap-2 rounded-xl border border-amber-200 bg-amber-50 px-4 py-3 text-xs font-medium text-amber-800">
          <AlertTriangle className="w-4 h-4" />
          <span>{lowCount} item{lowCount > 1 ? 's' : ''} at or below minimum reorder level.</span>
        </div>
      )}

      <div className="flex gap-2">
        <button onClick={() => setTab('items')} className={`px-3 py-1.5 rounded-lg text-xs font-medium ${tab === 'items' ? 'bg-brand-600 text-white' : 'bg-white border border-slate-200 text-slate-600'}`}>Stock Items</button>
        <button onClick={() => setTab('history')} className={`px-3 py-1.5 rounded-lg text-xs font-medium ${tab === 'history' ? 'bg-brand-600 text-white' : 'bg-white border border-slate-200 text-slate-600'}`}>Movement History</button>
      </div>

      <Card className="overflow-hidden">
        {tab === 'items' ? (
          isLoading ? <LoadingState /> : !items || items.length === 0 ? (
            <EmptyState title="No inventory items" description="Add materials and spare parts to track usage across jobs." />
          ) : (
            <div className="overflow-x-auto">
              <table className="w-full text-sm">
                <thead className="bg-slate-50 text-xs text-slate-500 text-left">
                  <tr>
                    <th className="px-4 py-3 font-medium">Item / SKU</th>
                    <th className="px-4 py-3 font-medium">Category</th>
                    <th className="px-4 py-3 font-medium">Stock</th>
                    <th className="px-4 py-3 font-medium">Buy / Sell</th>
                    <th className="px-4 py-3 font-medium">Alert</th>
                    <th className="px-4 py-3 font-medium text-right">Adjust</th>
                  </tr>
                </thead>
                <tbody className="divide-y divide-slate-100">
                  {items.map((it) => (
                    <tr key={it.id} className="hover:bg-slate-50">
                      <td className="px-4 py-3"><div className="font-medium text-slate-900">{it.name}</div><div className="text-[11px] text-slate-400">{it.sku}</div></td>
                      <td className="px-4 py-3 text-xs text-slate-600">{it.category}</td>
                      <td className="px-4 py-3 text-xs font-semibold tabular-nums">{it.availableQuantity} {it.unit} <span className="font-normal text-slate-400">(min {it.minStockLevel})</span></td>
                      <td className="px-4 py-3 text-xs tabular-nums">{formatINR(it.purchasePrice)} / <span className="font-medium">{formatINR(it.sellingPrice)}</span></td>
                      <td className="px-4 py-3">{it.lowStock ? <StatusBadge status="URGENT" label="Low Stock" /> : <StatusBadge status="ACTIVE" label="Healthy" />}</td>
                      <td className="px-4 py-3 text-right">
                        <Button size="sm" variant="secondary" onClick={() => { setAdjustTarget(it); setAdjustForm({ transactionType: 'PURCHASE', quantityDelta: '5', referenceNote: '' }); }}>
                          <ArrowUpDown className="w-3.5 h-3.5" /> Adjust
                        </Button>
                      </td>
                    </tr>
                  ))}
                </tbody>
              </table>
            </div>
          )
        ) : (
          <div className="overflow-x-auto">
            <table className="w-full text-xs">
              <thead className="bg-slate-50 text-slate-500 text-left">
                <tr>
                  <th className="px-4 py-2.5 font-medium">Item</th>
                  <th className="px-4 py-2.5 font-medium">Type</th>
                  <th className="px-4 py-2.5 font-medium">Delta</th>
                  <th className="px-4 py-2.5 font-medium">Balance After</th>
                  <th className="px-4 py-2.5 font-medium">Note</th>
                  <th className="px-4 py-2.5 font-medium">Time (IST)</th>
                </tr>
              </thead>
              <tbody className="divide-y divide-slate-100">
                {(txs ?? []).map((tx) => (
                  <tr key={tx.id}>
                    <td className="px-4 py-2.5 font-medium text-slate-800">{tx.itemName}</td>
                    <td className="px-4 py-2.5"><StatusBadge status={tx.transactionType} /></td>
                    <td className={`px-4 py-2.5 font-semibold tabular-nums ${tx.quantityDelta >= 0 ? 'text-emerald-600' : 'text-red-600'}`}>{tx.quantityDelta > 0 ? `+${tx.quantityDelta}` : tx.quantityDelta}</td>
                    <td className="px-4 py-2.5 tabular-nums">{tx.balanceAfter}</td>
                    <td className="px-4 py-2.5 text-slate-500">{tx.referenceNote || '—'}</td>
                    <td className="px-4 py-2.5 text-slate-400">{formatDateTimeIST(tx.createdAt)}</td>
                  </tr>
                ))}
              </tbody>
            </table>
          </div>
        )}
      </Card>

      <Modal open={itemModal} onClose={() => setItemModal(false)} title="Add Inventory Item" size="lg">
        <form onSubmit={(e) => { e.preventDefault(); createMut.mutate(); }} className="grid sm:grid-cols-2 gap-3.5">
          <Field label="Item Name" required><input required value={form.name} onChange={(e) => setForm({ ...form, name: e.target.value })} className={inputClass} /></Field>
          <Field label="SKU" required><input required value={form.sku} onChange={(e) => setForm({ ...form, sku: e.target.value })} className={inputClass} placeholder="CAP-45UF" /></Field>
          <Field label="Category" required><input required value={form.category} onChange={(e) => setForm({ ...form, category: e.target.value })} className={inputClass} /></Field>
          <Field label="Unit"><input value={form.unit} onChange={(e) => setForm({ ...form, unit: e.target.value })} className={inputClass} placeholder="PCS / CAN / FT" /></Field>
          <Field label="Opening Qty"><input type="number" step="0.5" value={form.availableQuantity} onChange={(e) => setForm({ ...form, availableQuantity: e.target.value })} className={inputClass} /></Field>
          <Field label="Minimum Stock Level"><input type="number" step="0.5" value={form.minStockLevel} onChange={(e) => setForm({ ...form, minStockLevel: e.target.value })} className={inputClass} /></Field>
          <Field label="Purchase Price (INR)"><input type="number" step="0.01" value={form.purchasePrice} onChange={(e) => setForm({ ...form, purchasePrice: e.target.value })} className={inputClass} /></Field>
          <Field label="Selling Price (INR)"><input type="number" step="0.01" value={form.sellingPrice} onChange={(e) => setForm({ ...form, sellingPrice: e.target.value })} className={inputClass} /></Field>
          <div className="sm:col-span-2 flex justify-end gap-2 pt-2">
            <Button type="button" variant="secondary" onClick={() => setItemModal(false)}>Cancel</Button>
            <Button type="submit" loading={createMut.isPending}>Add Item</Button>
          </div>
        </form>
      </Modal>

      <Modal open={Boolean(adjustTarget)} onClose={() => setAdjustTarget(null)} title={`Adjust Stock — ${adjustTarget?.name}`} size="sm">
        <form onSubmit={(e) => { e.preventDefault(); adjustMut.mutate(); }} className="space-y-3.5">
          <Field label="Transaction Type">
            <select value={adjustForm.transactionType} onChange={(e) => setAdjustForm({ ...adjustForm, transactionType: e.target.value })} className={inputClass}>
              <option value="PURCHASE">Purchase (+)</option>
              <option value="RETURN">Return (+)</option>
              <option value="JOB_USAGE">Usage Deduction (-)</option>
              <option value="ADJUSTMENT">Manual Delta (+/-)</option>
            </select>
          </Field>
          <Field label="Quantity" required><input type="number" step="0.5" required value={adjustForm.quantityDelta} onChange={(e) => setAdjustForm({ ...adjustForm, quantityDelta: e.target.value })} className={inputClass} /></Field>
          <Field label="Reference Note"><input value={adjustForm.referenceNote} onChange={(e) => setAdjustForm({ ...adjustForm, referenceNote: e.target.value })} className={inputClass} placeholder="PO number or reason" /></Field>
          <div className="flex justify-end gap-2 pt-2">
            <Button type="button" variant="secondary" onClick={() => setAdjustTarget(null)}>Cancel</Button>
            <Button type="submit" loading={adjustMut.isPending}>Update Stock</Button>
          </div>
        </form>
      </Modal>
    </div>
  );
};
