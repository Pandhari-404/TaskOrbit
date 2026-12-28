import React, { useState } from 'react';
import { useNavigate } from 'react-router-dom';
import { useMutation, useQuery, useQueryClient } from '@tanstack/react-query';
import { Orbit, LogOut, Star, Download, CalendarCheck } from 'lucide-react';
import { api, getApiError, unwrap } from '../../api/client';
import { Booking, Invoice, Job, PageResponse, ServiceItem } from '../../types';
import { useAuth } from '../../context/AuthContext';
import { useToast } from '../../context/ToastContext';
import { formatDateIST, formatINR, todayISO } from '../../lib/format';
import { Button, Card, Field, inputClass, Modal, StatusBadge } from '../../components/ui';

export const CustomerPortalPage: React.FC = () => {
  const { user, logout } = useAuth();
  const navigate = useNavigate();
  const toast = useToast();
  const qc = useQueryClient();
  const [tab, setTab] = useState<'services' | 'bookings' | 'invoices'>('services');
  const [bookSvc, setBookSvc] = useState<ServiceItem | null>(null);
  const [bookDate, setBookDate] = useState(todayISO());
  const [bookSlot, setBookSlot] = useState('10:00 - 11:00');
  const [bookDesc, setBookDesc] = useState('');
  const [reviewJob, setReviewJob] = useState<Job | null>(null);
  const [rating, setRating] = useState(5);
  const [comment, setComment] = useState('');

  const { data: services } = useQuery({
    queryKey: ['portal-services'],
    queryFn: () => unwrap<ServiceItem[]>(api.get('/services', { params: { availableOnly: true } })),
  });
  const { data: bookings } = useQuery({
    queryKey: ['portal-bookings'],
    queryFn: () => unwrap<PageResponse<Booking>>(api.get('/bookings', { params: { size: 30 } })),
  });
  const { data: jobs } = useQuery({
    queryKey: ['portal-jobs'],
    queryFn: () => unwrap<PageResponse<Job>>(api.get('/jobs', { params: { size: 30 } })),
  });
  const { data: invoices } = useQuery({
    queryKey: ['portal-invoices'],
    queryFn: () => unwrap<PageResponse<Invoice>>(api.get('/invoices', { params: { size: 30 } })),
  });

  const bookMut = useMutation({
    mutationFn: () => api.post('/bookings', {
      serviceId: bookSvc?.id, scheduledDate: bookDate, preferredTimeSlot: bookSlot, problemDescription: bookDesc,
    }),
    onSuccess: () => {
      qc.invalidateQueries({ queryKey: ['portal-bookings'] });
      toast.success('Service booking submitted!');
      setBookSvc(null);
      setBookDesc('');
      setTab('bookings');
    },
    onError: (err) => toast.error(getApiError(err)),
  });

  const payMut = useMutation({
    mutationFn: async (inv: Invoice) => {
      const order = await unwrap<{ orderId: string; simulationMode: boolean }>(
        api.post('/payments/orders', { invoiceId: inv.id, amountInr: inv.balanceAmount, paymentMethod: 'UPI' })
      );
      if (order.simulationMode) {
        await api.post('/payments/verify', { razorpayOrderId: order.orderId, razorpayPaymentId: 'pay_sim_' + Date.now(), razorpaySignature: 'sim' });
      }
    },
    onSuccess: () => {
      qc.invalidateQueries({ queryKey: ['portal-invoices'] });
      toast.success('Payment verified! Thank you.');
    },
    onError: (err) => toast.error(getApiError(err)),
  });

  const reviewMut = useMutation({
    mutationFn: () => api.post('/reviews', { jobId: reviewJob?.id, overallRating: rating, technicianRating: rating, serviceRating: rating, comment }),
    onSuccess: () => {
      toast.success('Thank you for your verified review!');
      setReviewJob(null);
      setComment('');
    },
    onError: (err) => toast.error(getApiError(err)),
  });

  return (
    <div className="min-h-screen bg-slate-50">
      <header className="bg-white border-b border-slate-200 sticky top-0 z-20">
        <div className="max-w-5xl mx-auto px-4 h-14 flex items-center justify-between">
          <div className="flex items-center gap-2">
            <Orbit className="w-5 h-5 text-brand-600" />
            <span className="font-bold text-slate-900">{user?.company?.name ?? 'TaskOrbit'}</span>
            <span className="text-xs text-slate-400 hidden sm:inline">· Customer Portal</span>
          </div>
          <button onClick={async () => { await logout(); navigate('/login'); }} className="inline-flex items-center gap-1.5 text-xs font-medium text-slate-600 hover:text-red-600">
            <LogOut className="w-4 h-4" /> Sign out
          </button>
        </div>
      </header>

      <main className="max-w-5xl mx-auto p-4 sm:p-6 space-y-5">
        <div className="flex gap-2">
          {([['services', 'Book Services'], ['bookings', 'My Bookings & Jobs'], ['invoices', 'Invoices & Payments']] as const).map(([k, l]) => (
            <button key={k} onClick={() => setTab(k)} className={`px-4 py-2 rounded-lg text-xs font-medium ${tab === k ? 'bg-brand-600 text-white' : 'bg-white border border-slate-200 text-slate-600'}`}>{l}</button>
          ))}
        </div>

        {tab === 'services' && (
          <div className="grid sm:grid-cols-2 lg:grid-cols-3 gap-4">
            {(services ?? []).map((s) => (
              <Card key={s.id} className="p-5 flex flex-col">
                <div className="text-[11px] font-medium text-brand-600">{s.categoryName || 'Service'}</div>
                <h3 className="text-sm font-semibold text-slate-900 mt-1">{s.name}</h3>
                <p className="text-xs text-slate-500 mt-1 flex-1">{s.description}</p>
                <div className="mt-4 flex items-center justify-between pt-3 border-t border-slate-100">
                  <div>
                    <div className="text-base font-bold text-slate-900 tabular-nums">{formatINR(s.basePriceInr)}</div>
                    <div className="text-[10px] text-slate-400">~{s.estimatedDurationMin} min · GST {s.gstApplicable ? `${s.gstRate}%` : 'Exempt'}</div>
                  </div>
                  <Button size="sm" onClick={() => setBookSvc(s)}><CalendarCheck className="w-3.5 h-3.5" /> Book</Button>
                </div>
              </Card>
            ))}
          </div>
        )}

        {tab === 'bookings' && (
          <div className="space-y-4">
            <Card className="p-4">
              <h2 className="text-sm font-semibold text-slate-900 mb-3">My Bookings</h2>
              <div className="divide-y divide-slate-100 text-xs">
                {(bookings?.content ?? []).length === 0 ? <p className="text-slate-400 py-4">No bookings yet.</p> : (bookings?.content ?? []).map((b) => (
                  <div key={b.id} className="py-3 flex flex-wrap justify-between gap-2">
                    <div><span className="font-semibold">{b.bookingRef}</span> · {b.serviceName} ({formatDateIST(b.scheduledDate)}, {b.preferredTimeSlot})</div>
                    <StatusBadge status={b.status} />
                  </div>
                ))}
              </div>
            </Card>
            <Card className="p-4">
              <h2 className="text-sm font-semibold text-slate-900 mb-3">Service Jobs & Ratings</h2>
              <div className="divide-y divide-slate-100 text-xs">
                {(jobs?.content ?? []).length === 0 ? <p className="text-slate-400 py-4">No jobs yet.</p> : (jobs?.content ?? []).map((j) => (
                  <div key={j.id} className="py-3 flex flex-wrap items-center justify-between gap-2">
                    <div><span className="font-semibold">{j.jobCode}</span> · {j.serviceName} {j.technicianName ? `· Tech: ${j.technicianName}` : ''}</div>
                    <div className="flex items-center gap-2">
                      <StatusBadge status={j.status} />
                      {j.status === 'COMPLETED' && (
                        <Button size="sm" variant="secondary" onClick={() => setReviewJob(j)}><Star className="w-3.5 h-3.5" /> Rate</Button>
                      )}
                    </div>
                  </div>
                ))}
              </div>
            </Card>
          </div>
        )}

        {tab === 'invoices' && (
          <Card className="divide-y divide-slate-100">
            {(invoices?.content ?? []).length === 0 ? <p className="p-6 text-xs text-slate-400 text-center">No invoices available.</p> : (invoices?.content ?? []).map((inv) => (
              <div key={inv.id} className="p-4 flex flex-wrap items-center justify-between gap-3 text-xs">
                <div>
                  <div className="font-semibold text-slate-900">{inv.invoiceNumber}</div>
                  <div className="text-slate-500">Total {formatINR(inv.totalAmount)} · Due {formatINR(inv.balanceAmount)}</div>
                </div>
                <div className="flex items-center gap-2">
                  <StatusBadge status={inv.status} />
                  <Button size="sm" variant="ghost" onClick={async () => {
                    const res = await api.get(`/invoices/${inv.id}/pdf`, { responseType: 'blob' });
                    const url = URL.createObjectURL(new Blob([res.data], { type: 'application/pdf' }));
                    const a = document.createElement('a'); a.href = url; a.download = `${inv.invoiceNumber.replace(/\//g, '-')}.pdf`; a.click(); URL.revokeObjectURL(url);
                  }}><Download className="w-3.5 h-3.5" /> PDF</Button>
                  {inv.balanceAmount > 0 && <Button size="sm" loading={payMut.isPending} onClick={() => payMut.mutate(inv)}>Pay Now</Button>}
                </div>
              </div>
            ))}
          </Card>
        )}
      </main>

      <Modal open={Boolean(bookSvc)} onClose={() => setBookSvc(null)} title={`Book ${bookSvc?.name}`} size="sm">
        <form onSubmit={(e) => { e.preventDefault(); bookMut.mutate(); }} className="space-y-3.5">
          <Field label="Preferred Date (IST)" required><input type="date" required value={bookDate} onChange={(e) => setBookDate(e.target.value)} className={inputClass} /></Field>
          <Field label="Time Slot">
            <select value={bookSlot} onChange={(e) => setBookSlot(e.target.value)} className={inputClass}>
              <option>09:00 - 10:00</option><option>10:00 - 11:00</option><option>11:00 - 12:00</option><option>14:00 - 15:00</option><option>16:00 - 17:00</option>
            </select>
          </Field>
          <Field label="Describe Issue"><textarea rows={3} value={bookDesc} onChange={(e) => setBookDesc(e.target.value)} className={inputClass} /></Field>
          <Button type="submit" className="w-full" loading={bookMut.isPending}>Confirm Booking</Button>
        </form>
      </Modal>

      <Modal open={Boolean(reviewJob)} onClose={() => setReviewJob(null)} title={`Rate ${reviewJob?.serviceName}`} size="sm">
        <form onSubmit={(e) => { e.preventDefault(); reviewMut.mutate(); }} className="space-y-3.5">
          <div className="flex gap-2 justify-center py-2">
            {[1, 2, 3, 4, 5].map((n) => (
              <button key={n} type="button" onClick={() => setRating(n)}>
                <Star className={`w-7 h-7 ${n <= rating ? 'text-amber-500 fill-amber-500' : 'text-slate-300'}`} />
              </button>
            ))}
          </div>
          <Field label="Feedback"><textarea rows={3} value={comment} onChange={(e) => setComment(e.target.value)} className={inputClass} placeholder="Share your experience..." /></Field>
          <Button type="submit" className="w-full" loading={reviewMut.isPending}>Submit Verified Review</Button>
        </form>
      </Modal>
    </div>
  );
};
