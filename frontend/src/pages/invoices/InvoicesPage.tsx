import React, { useState } from 'react';
import { useMutation, useQuery, useQueryClient } from '@tanstack/react-query';
import { Plus, Download, Send, IndianRupee, Eye } from 'lucide-react';
import { api, getApiError, unwrap } from '../../api/client';
import { Customer, Invoice, PageResponse } from '../../types';
import { useToast } from '../../context/ToastContext';
import { formatDateIST, formatINR, INDIAN_STATES } from '../../lib/format';
import { Button, Card, EmptyState, Field, inputClass, LoadingState, Modal, PageHeader, Pagination, StatusBadge } from '../../components/ui';

export const InvoicesPage: React.FC = () => {
  const qc = useQueryClient();
  const toast = useToast();
  const [page, setPage] = useState(0);
  const [createOpen, setCreateOpen] = useState(false);
  const [viewId, setViewId] = useState<string | null>(null);
  const [payTarget, setPayTarget] = useState<Invoice | null>(null);
  const [payMode, setPayMode] = useState<'CASH' | 'UPI' | 'RAZORPAY_TEST'>('UPI');
  const [payAmount, setPayAmount] = useState('');

  const [invForm, setInvForm] = useState({
    customerId: '', placeOfSupplyState: 'Maharashtra', description: 'AC Service & Maintenance',
    sacHsnCode: '998719', quantity: '1', unitPrice: '599', discountAmount: '0',
    taxMode: 'TAX_EXCLUSIVE', gstRate: '18',
  });

  const { data, isLoading } = useQuery({
    queryKey: ['invoices', page],
    queryFn: () => unwrap<PageResponse<Invoice>>(api.get('/invoices', { params: { page, size: 15 } })),
  });
  const { data: viewInv } = useQuery({
    queryKey: ['invoice-detail', viewId],
    queryFn: () => unwrap<Invoice>(api.get(`/invoices/${viewId}`)),
    enabled: Boolean(viewId),
  });
  const { data: customers } = useQuery({
    queryKey: ['customers-select'],
    queryFn: () => unwrap<PageResponse<Customer>>(api.get('/customers', { params: { size: 100 } })),
  });

  const createMut = useMutation({
    mutationFn: () =>
      api.post('/invoices', {
        customerId: invForm.customerId,
        placeOfSupplyState: invForm.placeOfSupplyState,
        items: [{
          description: invForm.description,
          sacHsnCode: invForm.sacHsnCode,
          quantity: Number(invForm.quantity),
          unitPrice: Number(invForm.unitPrice),
          discountAmount: Number(invForm.discountAmount || 0),
          taxMode: invForm.taxMode,
          gstRate: Number(invForm.gstRate),
        }],
      }),
    onSuccess: () => {
      qc.invalidateQueries({ queryKey: ['invoices'] });
      toast.success('GST Invoice generated.');
      setCreateOpen(false);
    },
    onError: (err) => toast.error(getApiError(err)),
  });

  const payMut = useMutation({
    mutationFn: async () => {
      if (!payTarget) return;
      const amt = Number(payAmount || payTarget.balanceAmount);
      if (payMode === 'RAZORPAY_TEST') {
        const order = await unwrap<{ orderId: string; simulationMode: boolean }>(
          api.post('/payments/orders', { invoiceId: payTarget.id, amountInr: amt, paymentMethod: 'UPI' })
        );
        if (order.simulationMode) {
          await api.post('/payments/verify', {
            razorpayOrderId: order.orderId,
            razorpayPaymentId: 'pay_sim_' + Date.now(),
            razorpaySignature: 'sim',
          });
        }
      } else {
        await api.post('/payments/cash', { invoiceId: payTarget.id, amountInr: amt, paymentMethod: payMode, referenceNote: `Recorded via ${payMode}` });
      }
    },
    onSuccess: () => {
      qc.invalidateQueries({ queryKey: ['invoices'] });
      qc.invalidateQueries({ queryKey: ['payments'] });
      toast.success('Payment verified and recorded.');
      setPayTarget(null);
    },
    onError: (err) => toast.error(getApiError(err)),
  });

  const downloadPdf = async (inv: Invoice) => {
    try {
      const res = await api.get(`/invoices/${inv.id}/pdf`, { responseType: 'blob' });
      const url = URL.createObjectURL(new Blob([res.data], { type: 'application/pdf' }));
      const a = document.createElement('a');
      a.href = url;
      a.download = `${inv.invoiceNumber.replace(/\//g, '-')}.pdf`;
      a.click();
      URL.revokeObjectURL(url);
    } catch (err) {
      toast.error(getApiError(err));
    }
  };

  return (
    <div className="space-y-4">
      <PageHeader
        title="Invoices & GST Billing"
        subtitle="Configurable CGST/SGST & IGST invoicing with FY numbering sequences and PDF export"
        actions={<Button onClick={() => setCreateOpen(true)}><Plus className="w-4 h-4" /> Create Invoice</Button>}
      />

      <Card className="overflow-hidden">
        {isLoading ? <LoadingState /> : !data || data.content.length === 0 ? (
          <EmptyState title="No invoices yet" description="Generate invoices directly from completed jobs or create one manually." />
        ) : (
          <>
            <div className="overflow-x-auto">
              <table className="w-full text-sm">
                <thead className="bg-slate-50 text-xs text-slate-500 text-left">
                  <tr>
                    <th className="px-4 py-3 font-medium">Invoice #</th>
                    <th className="px-4 py-3 font-medium">Customer</th>
                    <th className="px-4 py-3 font-medium">Date / Due</th>
                    <th className="px-4 py-3 font-medium">GST</th>
                    <th className="px-4 py-3 font-medium">Total</th>
                    <th className="px-4 py-3 font-medium">Balance</th>
                    <th className="px-4 py-3 font-medium">Status</th>
                    <th className="px-4 py-3 font-medium text-right">Actions</th>
                  </tr>
                </thead>
                <tbody className="divide-y divide-slate-100">
                  {data.content.map((inv) => (
                    <tr key={inv.id} className="hover:bg-slate-50">
                      <td className="px-4 py-3 font-semibold text-slate-900">{inv.invoiceNumber}</td>
                      <td className="px-4 py-3 text-xs text-slate-700">{inv.customerNameSnapshot}</td>
                      <td className="px-4 py-3 text-xs text-slate-500 whitespace-nowrap">{formatDateIST(inv.invoiceDate)}<div className="text-[11px] text-slate-400">Due {formatDateIST(inv.dueDate)}</div></td>
                      <td className="px-4 py-3 text-xs tabular-nums text-slate-600">{formatINR(inv.totalTaxAmount)}<div className="text-[10px] text-slate-400">{inv.interState ? 'IGST' : 'CGST+SGST'}</div></td>
                      <td className="px-4 py-3 text-xs font-semibold tabular-nums text-slate-900">{formatINR(inv.totalAmount)}</td>
                      <td className="px-4 py-3 text-xs font-medium tabular-nums text-amber-700">{formatINR(inv.balanceAmount)}</td>
                      <td className="px-4 py-3"><StatusBadge status={inv.status} /></td>
                      <td className="px-4 py-3 text-right">
                        <div className="inline-flex items-center gap-1">
                          <button onClick={() => setViewId(inv.id)} className="p-1.5 text-slate-500 hover:text-brand-600 rounded" title="View"><Eye className="w-4 h-4" /></button>
                          <button onClick={() => downloadPdf(inv)} className="p-1.5 text-slate-500 hover:text-brand-600 rounded" title="Download PDF"><Download className="w-4 h-4" /></button>
                          <button onClick={() => api.post(`/invoices/${inv.id}/send`).then(() => toast.success('Invoice notification sent.'))} className="p-1.5 text-slate-500 hover:text-brand-600 rounded" title="Send"><Send className="w-4 h-4" /></button>
                          {inv.balanceAmount > 0 && (
                            <Button size="sm" variant="secondary" onClick={() => { setPayTarget(inv); setPayAmount(String(inv.balanceAmount)); }}>
                              <IndianRupee className="w-3.5 h-3.5" /> Pay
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

      {/* Invoice Detail Modal */}
      <Modal open={Boolean(viewId)} onClose={() => setViewId(null)} title={viewInv?.invoiceNumber ?? 'Invoice'} size="xl">
        {!viewInv ? <LoadingState /> : (
          <div className="space-y-4 text-xs">
            <div className="grid sm:grid-cols-2 gap-4 bg-slate-50 rounded-lg p-4">
              <div><span className="text-slate-400">From</span><div className="font-semibold text-slate-900">{viewInv.companyNameSnapshot}</div><div className="text-slate-500">{viewInv.companyAddressSnapshot}</div>{viewInv.companyGstinSnapshot && <div className="text-slate-600">GSTIN: {viewInv.companyGstinSnapshot}</div>}</div>
              <div><span className="text-slate-400">Bill To</span><div className="font-semibold text-slate-900">{viewInv.customerNameSnapshot}</div><div className="text-slate-500">{viewInv.customerAddressSnapshot}</div>{viewInv.customerGstinSnapshot && <div className="text-slate-600">GSTIN: {viewInv.customerGstinSnapshot}</div>}</div>
            </div>
            <div className="overflow-x-auto border rounded-lg">
              <table className="w-full text-xs">
                <thead className="bg-slate-50 text-left text-slate-500">
                  <tr>
                    <th className="px-3 py-2">Item</th><th className="px-3 py-2">Qty</th><th className="px-3 py-2">Rate</th>
                    <th className="px-3 py-2">Taxable</th><th className="px-3 py-2">GST</th><th className="px-3 py-2 text-right">Total</th>
                  </tr>
                </thead>
                <tbody className="divide-y">
                  {viewInv.items.map((it) => (
                    <tr key={it.id}>
                      <td className="px-3 py-2">{it.description} {it.sacHsnCode ? `(${it.sacHsnCode})` : ''}</td>
                      <td className="px-3 py-2">{it.quantity}</td>
                      <td className="px-3 py-2 tabular-nums">{formatINR(it.unitPrice)}</td>
                      <td className="px-3 py-2 tabular-nums">{formatINR(it.taxableAmount)}</td>
                      <td className="px-3 py-2">{it.gstRate}%</td>
                      <td className="px-3 py-2 text-right font-medium tabular-nums">{formatINR(it.lineTotal)}</td>
                    </tr>
                  ))}
                </tbody>
              </table>
            </div>
            <div className="flex justify-end">
              <div className="w-64 space-y-1 text-right">
                <div className="flex justify-between"><span>Taxable</span><span className="tabular-nums">{formatINR(viewInv.taxableAmount)}</span></div>
                {viewInv.interState ? (
                  <div className="flex justify-between"><span>IGST</span><span className="tabular-nums">{formatINR(viewInv.igstAmount)}</span></div>
                ) : (
                  <>
                    <div className="flex justify-between"><span>CGST</span><span className="tabular-nums">{formatINR(viewInv.cgstAmount)}</span></div>
                    <div className="flex justify-between"><span>SGST</span><span className="tabular-nums">{formatINR(viewInv.sgstAmount)}</span></div>
                  </>
                )}
                <div className="flex justify-between font-bold text-sm border-t pt-1.5"><span>Grand Total</span><span className="tabular-nums">{formatINR(viewInv.totalAmount)}</span></div>
              </div>
            </div>
            <p className="text-[11px] text-slate-400">Note: Standard PDF invoice generated by TaskOrbit. Not a government-registered IRN e-invoice unless integrated with an authorized IRP/GSP.</p>
          </div>
        )}
      </Modal>

      {/* Create Invoice Modal */}
      <Modal open={createOpen} onClose={() => setCreateOpen(false)} title="Create GST Invoice" size="lg">
        <form onSubmit={(e) => { e.preventDefault(); createMut.mutate(); }} className="grid sm:grid-cols-2 gap-3.5">
          <Field label="Customer" required>
            <select required value={invForm.customerId} onChange={(e) => setInvForm({ ...invForm, customerId: e.target.value })} className={inputClass}>
              <option value="">Select customer...</option>
              {(customers?.content ?? []).map((c) => <option key={c.id} value={c.id}>{c.fullName} ({c.state})</option>)}
            </select>
          </Field>
          <Field label="Place of Supply State">
            <select value={invForm.placeOfSupplyState} onChange={(e) => setInvForm({ ...invForm, placeOfSupplyState: e.target.value })} className={inputClass}>
              {INDIAN_STATES.map((s) => <option key={s} value={s}>{s}</option>)}
            </select>
          </Field>
          <div className="sm:col-span-2"><Field label="Line Item Description" required><input required value={invForm.description} onChange={(e) => setInvForm({ ...invForm, description: e.target.value })} className={inputClass} /></Field></div>
          <Field label="SAC / HSN Code"><input value={invForm.sacHsnCode} onChange={(e) => setInvForm({ ...invForm, sacHsnCode: e.target.value })} className={inputClass} /></Field>
          <Field label="Quantity" required><input type="number" step="0.5" required value={invForm.quantity} onChange={(e) => setInvForm({ ...invForm, quantity: e.target.value })} className={inputClass} /></Field>
          <Field label="Unit Price (INR)" required><input type="number" step="0.01" required value={invForm.unitPrice} onChange={(e) => setInvForm({ ...invForm, unitPrice: e.target.value })} className={inputClass} /></Field>
          <Field label="Discount (INR)"><input type="number" step="0.01" value={invForm.discountAmount} onChange={(e) => setInvForm({ ...invForm, discountAmount: e.target.value })} className={inputClass} /></Field>
          <Field label="Tax Mode">
            <select value={invForm.taxMode} onChange={(e) => setInvForm({ ...invForm, taxMode: e.target.value })} className={inputClass}>
              <option value="TAX_EXCLUSIVE">Tax Exclusive</option>
              <option value="TAX_INCLUSIVE">Tax Inclusive</option>
              <option value="EXEMPT">Tax Exempt</option>
            </select>
          </Field>
          <Field label="GST Rate (%)"><input type="number" step="0.5" value={invForm.gstRate} onChange={(e) => setInvForm({ ...invForm, gstRate: e.target.value })} className={inputClass} /></Field>
          <div className="sm:col-span-2 flex justify-end gap-2 pt-2">
            <Button type="button" variant="secondary" onClick={() => setCreateOpen(false)}>Cancel</Button>
            <Button type="submit" loading={createMut.isPending}>Generate Invoice</Button>
          </div>
        </form>
      </Modal>

      {/* Collect Payment Modal */}
      <Modal open={Boolean(payTarget)} onClose={() => setPayTarget(null)} title={`Collect Payment — ${payTarget?.invoiceNumber}`} size="sm">
        <form onSubmit={(e) => { e.preventDefault(); payMut.mutate(); }} className="space-y-3.5">
          <Field label="Amount (INR)" required><input type="number" step="0.01" required value={payAmount} onChange={(e) => setPayAmount(e.target.value)} className={inputClass} /></Field>
          <Field label="Payment Method">
            <select value={payMode} onChange={(e) => setPayMode(e.target.value as 'CASH' | 'UPI' | 'RAZORPAY_TEST')} className={inputClass}>
              <option value="UPI">UPI (Record Paid)</option>
              <option value="CASH">Cash (Record Paid)</option>
              <option value="RAZORPAY_TEST">Razorpay Test Mode / Simulation</option>
            </select>
          </Field>
          {payMode === 'RAZORPAY_TEST' && (
            <p className="text-[11px] text-amber-700 bg-amber-50 border border-amber-200 rounded-lg p-2.5">
              Uses server-side order creation & verification. When live Razorpay test keys are not set, runs in clearly marked local test simulation mode.
            </p>
          )}
          <div className="flex justify-end gap-2 pt-2">
            <Button type="button" variant="secondary" onClick={() => setPayTarget(null)}>Cancel</Button>
            <Button type="submit" loading={payMut.isPending}>Confirm Payment</Button>
          </div>
        </form>
      </Modal>
    </div>
  );
};
