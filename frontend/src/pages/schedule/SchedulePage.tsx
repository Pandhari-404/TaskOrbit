import React, { useState } from 'react';
import { useQuery } from '@tanstack/react-query';
import { CalendarDays, Clock, User } from 'lucide-react';
import { api, unwrap } from '../../api/client';
import { PageResponse, Technician } from '../../types';
import { formatDateTimeIST, todayISO } from '../../lib/format';
import { Card, EmptyState, inputClass, LoadingState, PageHeader, StatusBadge } from '../../components/ui';

interface Appointment {
  id: string;
  jobId?: string | null;
  technicianId?: string | null;
  technicianName?: string | null;
  customerName?: string | null;
  title: string;
  startTime: string;
  endTime: string;
  status: string;
}

export const SchedulePage: React.FC = () => {
  const [view, setView] = useState<'day' | 'week' | 'month'>('week');
  const [baseDate, setBaseDate] = useState(todayISO());
  const [techId, setTechId] = useState('');

  const addDays = (iso: string, days: number) => {
    const d = new Date(`${iso}T00:00:00+05:30`);
    d.setDate(d.getDate() + days);
    return new Intl.DateTimeFormat('en-CA', { timeZone: 'Asia/Kolkata' }).format(d);
  };

  const endDate = view === 'day' ? baseDate : view === 'week' ? addDays(baseDate, 6) : addDays(baseDate, 30);

  const { data: appts, isLoading } = useQuery({
    queryKey: ['appointments', baseDate, endDate, techId],
    queryFn: () => unwrap<Appointment[]>(api.get('/appointments', { params: { start: baseDate, end: endDate, technicianId: techId || undefined } })),
  });
  const { data: techs } = useQuery({
    queryKey: ['techs-select'],
    queryFn: () => unwrap<PageResponse<Technician>>(api.get('/technicians', { params: { size: 50 } })),
  });

  return (
    <div className="space-y-4">
      <PageHeader
        title="Schedule & Calendar"
        subtitle="Technician-wise and time-windowed appointments in India Standard Time (Asia/Kolkata)"
      />

      <Card className="p-3.5 flex flex-wrap items-center justify-between gap-3">
        <div className="flex gap-1.5">
          {(['day', 'week', 'month'] as const).map((v) => (
            <button
              key={v}
              onClick={() => setView(v)}
              className={`px-3 py-1.5 rounded-lg text-xs font-medium capitalize ${view === v ? 'bg-brand-600 text-white' : 'bg-slate-100 text-slate-600 hover:bg-slate-200'}`}
            >
              {v}
            </button>
          ))}
        </div>
        <div className="flex flex-wrap items-center gap-2">
          <input type="date" value={baseDate} onChange={(e) => setBaseDate(e.target.value)} className={`${inputClass} w-auto`} />
          <select value={techId} onChange={(e) => setTechId(e.target.value)} className={`${inputClass} w-48`}>
            <option value="">All Technicians</option>
            {(techs?.content ?? []).map((t) => <option key={t.id} value={t.id}>{t.fullName}</option>)}
          </select>
        </div>
      </Card>

      <Card className="overflow-hidden">
        {isLoading ? <LoadingState /> : !appts || appts.length === 0 ? (
          <EmptyState title="No appointments in this window" description={`No scheduled service appointments between ${baseDate} and ${endDate} (IST).`} />
        ) : (
          <div className="divide-y divide-slate-100">
            {appts.map((a) => (
              <div key={a.id} className="flex flex-col sm:flex-row sm:items-center justify-between gap-2 px-5 py-3.5 hover:bg-slate-50">
                <div className="space-y-1">
                  <div className="flex items-center gap-2 text-sm font-medium text-slate-900">
                    <CalendarDays className="w-4 h-4 text-brand-600" />
                    <span>{a.title}</span>
                  </div>
                  <div className="flex flex-wrap items-center gap-x-4 gap-y-1 text-xs text-slate-500">
                    <span className="inline-flex items-center gap-1"><Clock className="w-3.5 h-3.5" /> {formatDateTimeIST(a.startTime)}</span>
                    <span className="inline-flex items-center gap-1"><User className="w-3.5 h-3.5" /> {a.technicianName || 'Unassigned'}</span>
                    {a.customerName && <span>Customer: {a.customerName}</span>}
                  </div>
                </div>
                <StatusBadge status={a.status} />
              </div>
            ))}
          </div>
        )}
      </Card>
    </div>
  );
};
