import React, { useState } from 'react';
import { useMutation, useQuery, useQueryClient } from '@tanstack/react-query';
import { Bell, CheckCheck, Star, Mail, MessageCircle } from 'lucide-react';
import { api, getApiError, unwrap } from '../../api/client';
import { NotificationItem } from '../../types';
import { useToast } from '../../context/ToastContext';
import { formatDateTimeIST } from '../../lib/format';
import { Button, Card, EmptyState, LoadingState, PageHeader, StatusBadge } from '../../components/ui';

export const NotificationsPage: React.FC = () => {
  const qc = useQueryClient();
  const toast = useToast();
  const { data: items, isLoading } = useQuery({
    queryKey: ['notifications'],
    queryFn: () => unwrap<NotificationItem[]>(api.get('/notifications')),
  });
  const { data: channels } = useQuery({
    queryKey: ['notification-channels'],
    queryFn: () => unwrap<{ inApp: boolean; emailConfigured: boolean; whatsappConfigured: boolean }>(api.get('/notifications/channels/status')),
  });

  const markAllMut = useMutation({
    mutationFn: () => api.post('/notifications/mark-all-read'),
    onSuccess: () => {
      qc.invalidateQueries({ queryKey: ['notifications'] });
      qc.invalidateQueries({ queryKey: ['unread-count'] });
      toast.success('All notifications marked read.');
    },
  });

  return (
    <div className="space-y-4">
      <PageHeader
        title="Notifications"
        subtitle="Real-time alerts across in-app, email, and WhatsApp Business channels"
        actions={<Button variant="secondary" size="sm" onClick={() => markAllMut.mutate()}><CheckCheck className="w-4 h-4" /> Mark All Read</Button>}
      />

      <div className="grid sm:grid-cols-3 gap-3 text-xs">
        <Card className="p-3.5 flex items-center justify-between"><span className="flex items-center gap-2 font-medium"><Bell className="w-4 h-4 text-brand-600" /> In-App</span><StatusBadge status="ACTIVE" label="Live" /></Card>
        <Card className="p-3.5 flex items-center justify-between"><span className="flex items-center gap-2 font-medium"><Mail className="w-4 h-4 text-slate-600" /> Email SMTP</span><StatusBadge status={channels?.emailConfigured ? 'ACTIVE' : 'PENDING'} label={channels?.emailConfigured ? 'Configured' : 'Dev Log Mode'} /></Card>
        <Card className="p-3.5 flex items-center justify-between"><span className="flex items-center gap-2 font-medium"><MessageCircle className="w-4 h-4 text-emerald-600" /> WhatsApp API</span><StatusBadge status={channels?.whatsappConfigured ? 'ACTIVE' : 'PENDING'} label={channels?.whatsappConfigured ? 'Configured' : 'Not Configured'} /></Card>
      </div>

      <Card className="overflow-hidden">
        {isLoading ? <LoadingState /> : !items || items.length === 0 ? (
          <EmptyState title="All caught up!" description="New bookings, assignments, and low-stock alerts appear here." />
        ) : (
          <div className="divide-y divide-slate-100">
            {items.map((n) => (
              <div key={n.id} className={`flex items-start justify-between gap-3 px-5 py-3.5 ${n.readFlag ? '' : 'bg-brand-50/40'}`}>
                <div>
                  <div className="text-sm font-medium text-slate-900">{n.title}</div>
                  <p className="text-xs text-slate-600 mt-0.5">{n.message}</p>
                  <p className="text-[11px] text-slate-400 mt-1">{formatDateTimeIST(n.createdAt)}</p>
                </div>
                {!n.readFlag && (
                  <button
                    onClick={() => api.patch(`/notifications/${n.id}/read`).then(() => { qc.invalidateQueries({ queryKey: ['notifications'] }); qc.invalidateQueries({ queryKey: ['unread-count'] }); })}
                    className="text-xs text-brand-600 font-medium hover:underline shrink-0"
                  >
                    Mark read
                  </button>
                )}
              </div>
            ))}
          </div>
        )}
      </Card>
    </div>
  );
};

interface ReviewRow {
  id: string; jobCode: string; customerName: string; technicianName?: string;
  serviceName?: string; overallRating: number; technicianRating: number; serviceRating: number;
  comment?: string; status: string; adminResponse?: string; createdAt: string;
}

export const ReviewsPage: React.FC = () => {
  const qc = useQueryClient();
  const toast = useToast();
  const [replyId, setReplyId] = useState<string | null>(null);
  const [replyText, setReplyText] = useState('');

  const { data: reviews, isLoading } = useQuery({
    queryKey: ['reviews'],
    queryFn: () => unwrap<ReviewRow[]>(api.get('/reviews')),
  });

  const modMut = useMutation({
    mutationFn: ({ id, adminResponse }: { id: string; adminResponse: string }) =>
      api.patch(`/reviews/${id}/moderate`, { status: 'PUBLISHED', adminResponse }),
    onSuccess: () => {
      qc.invalidateQueries({ queryKey: ['reviews'] });
      toast.success('Response posted.');
      setReplyId(null);
      setReplyText('');
    },
    onError: (err) => toast.error(getApiError(err)),
  });

  return (
    <div className="space-y-4">
      <PageHeader title="Customer Reviews" subtitle="Verified ratings submitted by customers after job completion" />
      {isLoading ? <LoadingState /> : !reviews || reviews.length === 0 ? (
        <Card><EmptyState title="No verified reviews yet" description="Customers can submit reviews once their service jobs are marked completed." /></Card>
      ) : (
        <div className="grid md:grid-cols-2 gap-4">
          {reviews.map((r) => (
            <Card key={r.id} className="p-5 space-y-2.5 text-xs">
              <div className="flex items-start justify-between">
                <div>
                  <div className="text-sm font-semibold text-slate-900">{r.customerName}</div>
                  <div className="text-slate-400">{r.jobCode} · {r.serviceName} {r.technicianName ? `· Tech: ${r.technicianName}` : ''}</div>
                </div>
                <span className="inline-flex items-center gap-1 bg-amber-50 text-amber-700 font-semibold px-2 py-0.5 rounded-full">
                  <Star className="w-3.5 h-3.5 fill-amber-500 text-amber-500" /> {r.overallRating}/5
                </span>
              </div>
              {r.comment && <p className="text-slate-700 leading-relaxed">{r.comment}</p>}
              {r.adminResponse && (
                <div className="bg-slate-50 border border-slate-100 rounded-lg p-2.5 text-slate-600">
                  <span className="font-semibold text-slate-800">Owner response:</span> {r.adminResponse}
                </div>
              )}
              <div className="flex items-center justify-between pt-2 border-t border-slate-100 text-slate-400">
                <span>Tech: {r.technicianRating}/5 · Service: {r.serviceRating}/5</span>
                <button onClick={() => setReplyId(r.id)} className="text-brand-600 font-medium hover:underline">Respond</button>
              </div>
              {replyId === r.id && (
                <div className="flex gap-2 pt-1">
                  <input value={replyText} onChange={(e) => setReplyText(e.target.value)} placeholder="Write thank you / response..." className="flex-1 border rounded-lg px-2.5 py-1.5" />
                  <Button size="sm" onClick={() => modMut.mutate({ id: r.id, adminResponse: replyText })}>Send</Button>
                </div>
              )}
            </Card>
          ))}
        </div>
      )}
    </div>
  );
};
