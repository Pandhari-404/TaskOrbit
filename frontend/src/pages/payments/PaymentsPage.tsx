import React, { useState } from 'react';
import { useMutation, useQuery, useQueryClient } from '@tanstack/react-query';
import { ShieldCheck, RotateCcw } from 'lucide-react';
import { api, getApiError, unwrap } from '../../api/client';
import { PageResponse, Payment } from '../../types';
import { useToast } from '../../context/ToastContext';
import { formatDateTimeIST, formatINR } from '../../lib/format';
import { Card, ConfirmDialog, EmptyState, LoadingState, PageHeader, Pagination, StatusBadge } from '../../components/ui';

export const PaymentsPage: React.FC = () => {
  const qc = useQueryClient();
  const toast = useToast();
  const [page, setPage] = useState(0);
  const [refundTarget, setRefundTarget] = useState<Payment | null>(null);

  const { data, isLoading } = useQuery({
    queryKey: ['payments', page],
    queryFn: () => unwrap<PageResponse<Payment>>(api.get('/payments', { params: { page, size: 15 } })),
  });
  const { data: gw } = useQuery({
    queryKey: ['gateway-status'],
    queryFn: () => unwrap<{ razorpayConfigured: boolean; mode: string }>(api.get('/payments/gateway-status')),
  });

  const refundMut = useMutation({
    mutationFn: (id: string) => api.post(`/payments/${id}/refund`, { reason: 'Admin refund issued' }),
    onSuccess: () => {
      qc.invalidateQueries({ queryKey: ['payments'] });
      qc.invalidateQueries({ queryKey: ['invoices'] });
      toast.success('Payment refunded and invoice balance updated.');
      setRefundTarget(null);
    },
    onError: (err) => toast.error(getApiError(err)),
  });

  return (
    <div className="space-y-4">
      <PageHeader
        title="Payments"
        subtitle="UPI, Razorpay test-mode transactions, cash receipts, and refunds"
        actions={
          <span className="inline-flex items-center gap-1.5 text-xs font-medium bg-emerald-50 text-emerald-700 px-3 py-1.5 rounded-full ring-1 ring-emerald-200">
            <ShieldCheck className="w-3.5 h-3.5" />
            {gw?.razorpayConfigured ? 'Razorpay Test Mode Active' : 'Local Test Simulation Mode'}
          </span>
        }
      />

      <Card className="overflow-hidden">
        {isLoading ? <LoadingState /> : !data || data.content.length === 0 ? (
          <EmptyState title="No payment transactions yet" description="Collect payments from the Invoices page to view verified receipts here." />
        ) : (
          <>
            <div className="overflow-x-auto">
              <table className="w-full text-sm">
                <thead className="bg-slate-50 text-xs text-slate-500 text-left">
                  <tr>
                    <th className="px-4 py-3 font-medium">Receipt</th>
                    <th className="px-4 py-3 font-medium">Invoice</th>
                    <th className="px-4 py-3 font-medium">Customer</th>
                    <th className="px-4 py-3 font-medium">Method / Provider</th>
                    <th className="px-4 py-3 font-medium">Amount</th>
                    <th className="px-4 py-3 font-medium">Paid At</th>
                    <th className="px-4 py-3 font-medium">Status</th>
                    <th className="px-4 py-3 font-medium text-right">Action</th>
                  </tr>
                </thead>
                <tbody className="divide-y divide-slate-100">
                  {data.content.map((p) => (
                    <tr key={p.id} className="hover:bg-slate-50">
                      <td className="px-4 py-3 font-semibold text-slate-900">{p.receiptNumber}</td>
                      <td className="px-4 py-3 text-xs text-slate-700">{p.invoiceNumber}</td>
                      <td className="px-4 py-3 text-xs text-slate-700">{p.customerName}</td>
                      <td className="px-4 py-3 text-xs text-slate-600">{p.paymentMethod} <span className="text-slate-400">({p.gatewayProvider})</span></td>
                      <td className="px-4 py-3 text-xs font-semibold tabular-nums text-slate-900">{formatINR(p.amountInr)}</td>
                      <td className="px-4 py-3 text-xs text-slate-500 whitespace-nowrap">{formatDateTimeIST(p.paidAt || p.createdAt)}</td>
                      <td className="px-4 py-3"><StatusBadge status={p.status} /></td>
                      <td className="px-4 py-3 text-right">
                        {p.status === 'PAID' && (
                          <button onClick={() => setRefundTarget(p)} className="inline-flex items-center gap-1 text-xs text-red-600 hover:underline">
                            <RotateCcw className="w-3.5 h-3.5" /> Refund
                          </button>
                        )}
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

      <ConfirmDialog
        open={Boolean(refundTarget)}
        title="Issue payment refund?"
        message={`Refund ${formatINR(refundTarget?.amountInr)} for receipt ${refundTarget?.receiptNumber}? The invoice balance will be restored.`}
        confirmLabel="Refund"
        danger
        loading={refundMut.isPending}
        onConfirm={() => refundTarget && refundMut.mutate(refundTarget.id)}
        onCancel={() => setRefundTarget(null)}
      />
    </div>
  );
};
