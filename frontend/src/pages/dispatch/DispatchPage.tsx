import React, { useState } from 'react';
import { useMutation, useQuery, useQueryClient } from '@tanstack/react-query';
import { Sparkles, UserCheck } from 'lucide-react';
import { api, getApiError, unwrap } from '../../api/client';
import { Job, Technician } from '../../types';
import { useToast } from '../../context/ToastContext';
import { todayISO } from '../../lib/format';
import { Button, Card, inputClass, LoadingState, Modal, PageHeader, StatusBadge } from '../../components/ui';
import { MapPanel } from '../../components/shared/MapPanel';

interface DispatchBoard {
  date: string;
  unassignedJobs: Job[];
  assignedJobs: Job[];
  technicians: Technician[];
}

interface Suggestion {
  technicianId: string;
  technicianName: string;
  phone: string;
  availabilityStatus: string;
  skills: string[];
  activeJobsToday: number;
  distanceKm?: number | null;
  score: number;
  reasons: string;
}

export const DispatchPage: React.FC = () => {
  const qc = useQueryClient();
  const toast = useToast();
  const [date, setDate] = useState(todayISO());
  const [pinCode, setPinCode] = useState('');
  const [suggestJob, setSuggestJob] = useState<Job | null>(null);

  const { data: board, isLoading } = useQuery({
    queryKey: ['dispatch-board', date, pinCode],
    queryFn: () => unwrap<DispatchBoard>(api.get('/dispatch/board', { params: { date, pinCode: pinCode || undefined } })),
  });

  const { data: suggestions, isLoading: loadingSug } = useQuery({
    queryKey: ['dispatch-suggestions', suggestJob?.id],
    queryFn: () => unwrap<Suggestion[]>(api.get(`/dispatch/jobs/${suggestJob?.id}/suggestions`)),
    enabled: Boolean(suggestJob),
  });

  const assignMut = useMutation({
    mutationFn: ({ jobId, technicianId, score }: { jobId: string; technicianId: string; score?: number }) =>
      api.post(`/jobs/${jobId}/assign`, { technicianId, assignmentType: score ? 'SMART' : 'MANUAL', score }),
    onSuccess: () => {
      qc.invalidateQueries({ queryKey: ['dispatch-board'] });
      toast.success('Technician assigned to job.');
      setSuggestJob(null);
    },
    onError: (err) => toast.error(getApiError(err)),
  });

  const mapMarkers = [
    ...(board?.unassignedJobs ?? [])
      .filter((j) => j.latitude != null && j.longitude != null)
      .map((j) => ({ id: j.id, label: j.jobCode, sublabel: `${j.serviceName} · ${j.serviceAddress}`, lat: j.latitude!, lng: j.longitude!, type: 'job' as const })),
    ...(board?.assignedJobs ?? [])
      .filter((j) => j.latitude != null && j.longitude != null)
      .map((j) => ({ id: j.id, label: j.jobCode, sublabel: `${j.serviceName} (${j.technicianName})`, lat: j.latitude!, lng: j.longitude!, type: 'job' as const })),
    ...(board?.technicians ?? [])
      .filter((t) => t.locationTrackingConsent && t.lastLatitude != null && t.lastLongitude != null)
      .map((t) => ({ id: t.id, label: t.fullName, sublabel: `${t.availabilityStatus} · Consented GPS`, lat: t.lastLatitude!, lng: t.lastLongitude!, type: 'technician' as const })),
  ];

  return (
    <div className="space-y-5">
      <PageHeader
        title="Dispatch Center"
        subtitle="Match open jobs with available technicians using smart skill, workload, and PIN scoring"
        actions={
          <>
            <input type="date" value={date} onChange={(e) => setDate(e.target.value)} className={`${inputClass} w-auto`} />
            <input placeholder="Filter PIN..." value={pinCode} onChange={(e) => setPinCode(e.target.value)} className={`${inputClass} w-32`} />
          </>
        }
      />

      {isLoading || !board ? <LoadingState /> : (
        <div className="grid lg:grid-cols-3 gap-4">
          {/* Unassigned column */}
          <Card className="p-4 space-y-3">
            <div className="flex items-center justify-between">
              <h2 className="text-sm font-semibold text-slate-900">Unassigned Jobs</h2>
              <span className="text-xs font-semibold bg-amber-50 text-amber-700 px-2 py-0.5 rounded-full">{board.unassignedJobs.length}</span>
            </div>
            {board.unassignedJobs.length === 0 ? (
              <p className="text-xs text-slate-400 py-8 text-center">All jobs for this date are assigned.</p>
            ) : (
              board.unassignedJobs.map((j) => (
                <div key={j.id} className="rounded-lg border border-slate-200 p-3 space-y-2 bg-white">
                  <div className="flex items-start justify-between gap-2">
                    <div>
                      <div className="text-xs font-semibold text-slate-900">{j.jobCode} · {j.serviceName}</div>
                      <div className="text-[11px] text-slate-500 mt-0.5">{j.customerName} · {j.scheduledTime} IST · PIN {j.pinCode}</div>
                    </div>
                    <StatusBadge status={j.priority} />
                  </div>
                  <div className="flex justify-end">
                    <Button size="sm" onClick={() => setSuggestJob(j)}>
                      <Sparkles className="w-3.5 h-3.5" /> Smart Assign
                    </Button>
                  </div>
                </div>
              ))
            )}
          </Card>

          {/* Assigned column */}
          <Card className="p-4 space-y-3">
            <div className="flex items-center justify-between">
              <h2 className="text-sm font-semibold text-slate-900">Assigned & Active Jobs</h2>
              <span className="text-xs font-semibold bg-blue-50 text-blue-700 px-2 py-0.5 rounded-full">{board.assignedJobs.length}</span>
            </div>
            {board.assignedJobs.length === 0 ? (
              <p className="text-xs text-slate-400 py-8 text-center">No assigned jobs for this date.</p>
            ) : (
              board.assignedJobs.map((j) => (
                <div key={j.id} className="rounded-lg border border-slate-200 p-3 space-y-1.5">
                  <div className="flex items-start justify-between gap-2">
                    <div className="text-xs font-semibold text-slate-900">{j.jobCode} · {j.serviceName}</div>
                    <StatusBadge status={j.status} />
                  </div>
                  <div className="text-[11px] text-slate-500">{j.customerName} · {j.scheduledTime} IST</div>
                  <div className="text-[11px] font-medium text-brand-700 flex items-center gap-1">
                    <UserCheck className="w-3.5 h-3.5" /> {j.technicianName}
                  </div>
                </div>
              ))
            )}
          </Card>

          {/* Techs + Map */}
          <div className="space-y-4">
            <Card className="p-4 space-y-2.5">
              <h2 className="text-sm font-semibold text-slate-900">Technicians ({board.technicians.length})</h2>
              <div className="space-y-2 max-h-56 overflow-y-auto">
                {board.technicians.map((t) => (
                  <div key={t.id} className="flex items-center justify-between text-xs border border-slate-100 rounded-lg px-3 py-2">
                    <div className="min-w-0">
                      <div className="font-medium text-slate-900 truncate">{t.fullName}</div>
                      <div className="text-[11px] text-slate-400 truncate">PIN: {t.pinCodesServed || '—'} · {t.activeJobs} active</div>
                    </div>
                    <StatusBadge status={t.availabilityStatus} />
                  </div>
                ))}
              </div>
            </Card>
            <MapPanel markers={mapMarkers} title="Live Dispatch Map" />
          </div>
        </div>
      )}

      <Modal open={Boolean(suggestJob)} onClose={() => setSuggestJob(null)} title={`Smart Assignment Suggestions — ${suggestJob?.jobCode}`} subtitle="Ranked by skills, availability, active workload, PIN match, and consented distance." size="md">
        {loadingSug ? <LoadingState label="Scoring suitable technicians..." /> : (
          <div className="space-y-2.5">
            {(suggestions ?? []).map((s) => (
              <div key={s.technicianId} className="flex items-center justify-between gap-3 border border-slate-200 rounded-lg p-3">
                <div className="min-w-0">
                  <div className="flex items-center gap-2">
                    <span className="text-sm font-semibold text-slate-900">{s.technicianName}</span>
                    <span className="text-[11px] font-semibold text-emerald-700 bg-emerald-50 px-2 py-0.5 rounded-full">{s.score} pts</span>
                    <StatusBadge status={s.availabilityStatus} />
                  </div>
                  <p className="text-xs text-slate-500 mt-1">{s.reasons || 'Available technician'}</p>
                </div>
                <Button size="sm" loading={assignMut.isPending} onClick={() => suggestJob && assignMut.mutate({ jobId: suggestJob.id, technicianId: s.technicianId, score: s.score })}>
                  Assign
                </Button>
              </div>
            ))}
          </div>
        )}
      </Modal>
    </div>
  );
};
